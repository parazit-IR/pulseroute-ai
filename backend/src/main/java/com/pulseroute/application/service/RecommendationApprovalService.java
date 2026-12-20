package com.pulseroute.application.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.pulseroute.domain.exception.ConflictOperationException;
import com.pulseroute.domain.exception.DomainInvariantException;
import com.pulseroute.domain.exception.EntityNotFoundException;
import com.pulseroute.domain.exception.ForbiddenOperationException;
import com.pulseroute.domain.exception.PolicyViolationException;
import com.pulseroute.domain.model.ApprovalPolicyGuard;
import com.pulseroute.domain.model.InventoryStockCalculator;
import com.pulseroute.domain.model.RecommendationStatus;
import com.pulseroute.domain.model.ReservationStatus;
import com.pulseroute.infrastructure.config.OperationalMetrics;
import com.pulseroute.infrastructure.persistence.entity.*;
import com.pulseroute.infrastructure.persistence.repository.*;
import com.pulseroute.infrastructure.security.AuthenticatedActor;
import com.pulseroute.infrastructure.security.SecurityConfig;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.*;
import java.util.stream.Collectors;

@Service
public class RecommendationApprovalService {

    private final RecommendationRepository recommendationRepository;
    private final ApprovalRecordRepository approvalRecordRepository;
    private final InventoryItemRepository inventoryItemRepository;
    private final InventoryReservationRepository inventoryReservationRepository;
    private final InventoryMovementRepository inventoryMovementRepository;
    private final ShipmentRepository shipmentRepository;
    private final WarehouseRepository warehouseRepository;
    private final FleetVehicleRepository fleetVehicleRepository;
    private final OperationalAlertRepository operationalAlertRepository;
    private final DemandForecastRepository demandForecastRepository;
    private final AuditService auditService;
    private final OperationalMetrics metrics;
    private final ObjectMapper objectMapper;
    private final PolicyEnforcementService policyEnforcementService;
    private final PolicyInvalidationHelper policyInvalidationHelper;

    public RecommendationApprovalService(
            RecommendationRepository recommendationRepository,
            ApprovalRecordRepository approvalRecordRepository,
            InventoryItemRepository inventoryItemRepository,
            InventoryReservationRepository inventoryReservationRepository,
            InventoryMovementRepository inventoryMovementRepository,
            ShipmentRepository shipmentRepository,
            WarehouseRepository warehouseRepository,
            FleetVehicleRepository fleetVehicleRepository,
            OperationalAlertRepository operationalAlertRepository,
            DemandForecastRepository demandForecastRepository,
            AuditService auditService,
            OperationalMetrics metrics,
            ObjectMapper objectMapper,
            PolicyEnforcementService policyEnforcementService,
            PolicyInvalidationHelper policyInvalidationHelper
    ) {
        this.recommendationRepository = recommendationRepository;
        this.approvalRecordRepository = approvalRecordRepository;
        this.inventoryItemRepository = inventoryItemRepository;
        this.inventoryReservationRepository = inventoryReservationRepository;
        this.inventoryMovementRepository = inventoryMovementRepository;
        this.shipmentRepository = shipmentRepository;
        this.warehouseRepository = warehouseRepository;
        this.fleetVehicleRepository = fleetVehicleRepository;
        this.operationalAlertRepository = operationalAlertRepository;
        this.demandForecastRepository = demandForecastRepository;
        this.auditService = auditService;
        this.metrics = metrics;
        this.objectMapper = objectMapper;
        this.policyEnforcementService = policyEnforcementService;
        this.policyInvalidationHelper = policyInvalidationHelper;
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> listRecommendations(String status) {
        List<Recommendation> list = (status != null && !status.isBlank())
                ? recommendationRepository.findByStatusOrderByCreatedAtDesc(status.trim().toUpperCase())
                : recommendationRepository.findAllByOrderByCreatedAtDesc();
        return list.stream().map(this::toRecommendationDto).toList();
    }

    @Transactional(readOnly = true)
    public Map<String, Object> getApprovalsView() {
        List<Map<String, Object>> pending = recommendationRepository
                .findByStatusOrderByCreatedAtDesc(RecommendationStatus.PENDING_APPROVAL.name())
                .stream().map(this::toRecommendationDto).toList();
        List<Map<String, Object>> history = approvalRecordRepository.findTop100ByOrderByCreatedAtDesc()
                .stream().map(this::toApprovalRecordDto).toList();
        Map<String, Object> resp = new LinkedHashMap<>();
        resp.put("pending", pending);
        resp.put("history", history);
        return resp;
    }

    @Transactional
    public Map<String, Object> createRecommendation(Map<String, Object> payload) {
        AuthenticatedActor actor = SecurityConfig.currentActor();
        boolean createdByAi = Boolean.TRUE.equals(payload.get("createdByAi"));
        String createdBy = payload.get("createdBy") instanceof String s && !s.isBlank()
                ? s.trim()
                : (createdByAi ? "ai-agent" : actor.username());

        String statusStr = payload.get("status") instanceof String s && !s.isBlank()
                ? s.trim().toUpperCase()
                : RecommendationStatus.PENDING_APPROVAL.name();
        if (!RecommendationStatus.DRAFT.name().equals(statusStr)
                && !RecommendationStatus.PENDING_APPROVAL.name().equals(statusStr)) {
            throw new DomainInvariantException("New recommendation must start in DRAFT or PENDING_APPROVAL status");
        }

        String destination = requireString(payload, "destinationWarehouseCode");
        String sku = requireString(payload, "productSku");
        String recType = payload.get("recommendationType") instanceof String s && !s.isBlank()
                ? s.trim().toUpperCase()
                : "INVENTORY_REDISTRIBUTION";

        List<Map<String, Object>> allocations = extractAllocations(payload);
        if (allocations.isEmpty()) {
            throw new DomainInvariantException("Recommendation must include at least one transfer allocation");
        }

        // Enforce active mandatory outbound policies on every allocation source before creation
        PolicyEnforcementService.PolicySnapshotBundle snapshot =
                policyEnforcementService.getActiveMandatoryPolicySnapshot();
        for (Map<String, Object> alloc : allocations) {
            String src = String.valueOf(alloc.get("sourceWarehouseCode"));
            policyEnforcementService.assertOutboundAllowed(src, "INTER_WAREHOUSE_TRANSFER", false);
        }

        int totalCartons = allocations.stream().mapToInt(a -> toInt(a.get("quantityCartons"), 0)).sum();
        if (totalCartons <= 0) {
            throw new DomainInvariantException("Total transfer cartons must be strictly positive");
        }
        long estCost = payload.containsKey("estimatedCostToman")
                ? toLong(payload.get("estimatedCostToman"), 0L)
                : allocations.stream().mapToLong(a -> toLong(a.get("costToman"), 0L)).sum();
        long baselineCost = toLong(payload.get("baselineCostToman"), estCost);
        long savings = toLong(payload.get("estimatedSavingsToman"), Math.max(0L, baselineCost - estCost));

        String primarySource = String.valueOf(allocations.get(0).get("sourceWarehouseCode"));
        String code = payload.get("recommendationCode") instanceof String s && !s.isBlank()
                ? s.trim()
                : "REC-" + destination + "-" + UUID.randomUUID().toString().substring(0, 6).toUpperCase();

        Recommendation rec = new Recommendation();
        rec.setRecommendationCode(code);
        rec.setRecommendationType(recType);
        rec.setStatus(statusStr);
        rec.setSourceWarehouseCode(primarySource);
        rec.setDestinationWarehouseCode(destination);
        rec.setProductSku(sku);
        rec.setTotalTransferCartons(totalCartons);
        rec.setEstimatedCostToman(estCost);
        rec.setBaselineCostToman(baselineCost);
        rec.setEstimatedSavingsToman(savings);
        rec.setScenarioCode(payload.get("scenarioCode") instanceof String s ? s : null);
        rec.setAllocationsJson(toJson(allocations));
        rec.setRationaleEn(payload.get("rationaleEn") instanceof String s && !s.isBlank()
                ? s : "Operational redistribution recommendation for " + destination + " (" + sku + ").");
        rec.setRationaleFa(payload.get("rationaleFa") instanceof String s && !s.isBlank()
                ? s : "پیشنهاد انتقال موجودی برای انبار " + destination + " (" + sku + ").");
        rec.setPolicyCitationsJson(toJson(payload.getOrDefault("policyCitations", List.of())));
        rec.setPolicyEpochAtCreation(snapshot.epoch());
        rec.setAppliedPoliciesJson(toJson(payload.getOrDefault("appliedPolicies",
                policyEnforcementService.buildPolicySummaryList(snapshot.activeMandatoryPolicies()))));
        rec.setUnfulfilledShortageCartons(toInt(payload.get("unfulfilledShortageCartons"), 0));
        rec.setFeasibilityStatus(payload.get("feasibilityStatus") instanceof String fs && !fs.isBlank()
                ? fs.trim().toUpperCase(Locale.ROOT) : "FEASIBLE");
        rec.setPolicyInvalidated(false);
        rec.setCreatedBy(createdBy);
        rec.setCreatedByAi(createdByAi);
        Instant now = Instant.now();
        rec.setCreatedAt(now);
        rec.setUpdatedAt(now);

        Recommendation saved = recommendationRepository.save(rec);
        auditService.record("RECOMMENDATION", "RECOMMENDATION_CREATED", "RECOMMENDATION", saved.getRecommendationCode(),
                Map.of("status", saved.getStatus(), "createdBy", createdBy, "createdByAi", createdByAi, "totalTransferCartons", totalCartons));
        return toRecommendationDto(saved);
    }

    @Transactional
    public Map<String, Object> submitRecommendation(Long id) {
        AuthenticatedActor actor = SecurityConfig.currentActor();
        Recommendation rec = recommendationRepository.findById(id)
                .orElseThrow(() -> new EntityNotFoundException("Recommendation", String.valueOf(id)));
        RecommendationStatus current = RecommendationStatus.fromString(rec.getStatus());
        current.assertCanTransitionTo(RecommendationStatus.PENDING_APPROVAL);

        List<Map<String, Object>> allocations = parseJsonList(rec.getAllocationsJson());
        for (Map<String, Object> alloc : allocations) {
            String src = String.valueOf(alloc.get("sourceWarehouseCode"));
            policyEnforcementService.assertOutboundAllowed(src, "INTER_WAREHOUSE_TRANSFER", false);
        }

        rec.setStatus(RecommendationStatus.PENDING_APPROVAL.name());
        rec.setUpdatedAt(Instant.now());
        Recommendation saved = recommendationRepository.saveAndFlush(rec);

        approvalRecordRepository.save(new ApprovalRecord(
                saved.getId(), "SUBMITTED", actor.username(), actor.role(),
                "Submitted for Human-in-the-Loop approval", saved.getVersion(), Instant.now()
        ));
        auditService.record("APPROVAL", "RECOMMENDATION_SUBMITTED", "RECOMMENDATION", saved.getRecommendationCode(),
                Map.of("from", current.name(), "to", RecommendationStatus.PENDING_APPROVAL.name()));
        return toRecommendationDto(saved);
    }

    @Transactional
    public Map<String, Object> cancelRecommendation(Long id, String reason) {
        AuthenticatedActor actor = SecurityConfig.currentActor();
        Recommendation rec = recommendationRepository.findById(id)
                .orElseThrow(() -> new EntityNotFoundException("Recommendation", String.valueOf(id)));
        RecommendationStatus current = RecommendationStatus.fromString(rec.getStatus());
        current.assertCanTransitionTo(RecommendationStatus.CANCELLED);

        // Release any active reservations tied to this recommendation
        List<InventoryReservation> reservations = inventoryReservationRepository.findByRecommendationId(rec.getId());
        Instant now = Instant.now();
        for (InventoryReservation res : reservations) {
            if (ReservationStatus.ACTIVE.name().equals(res.getStatus())) {
                inventoryItemRepository.findByWarehouseCodeAndProductSkuForUpdate(res.getWarehouseCode(), res.getProductSku())
                        .ifPresent(inv -> {
                            inv.setReservedCartons(Math.max(0, inv.getReservedCartons() - res.getReservedCartons()));
                            inv.setUpdatedAt(now);
                            inventoryItemRepository.save(inv);
                        });
                res.setStatus(ReservationStatus.RELEASED.name());
                res.setResolvedAt(now);
                inventoryReservationRepository.save(res);
            }
        }

        rec.setStatus(RecommendationStatus.CANCELLED.name());
        rec.setRejectionReason(reason != null && !reason.isBlank() ? reason : "Cancelled by operator");
        rec.setUpdatedAt(now);
        Recommendation saved = recommendationRepository.saveAndFlush(rec);

        approvalRecordRepository.save(new ApprovalRecord(
                saved.getId(), "CANCELLED", actor.username(), actor.role(),
                rec.getRejectionReason(), saved.getVersion(), now
        ));
        auditService.record("APPROVAL", "RECOMMENDATION_CANCELLED", "RECOMMENDATION", saved.getRecommendationCode(),
                Map.of("reason", rec.getRejectionReason()));
        return toRecommendationDto(saved);
    }

    @Transactional
    public Map<String, Object> reserveRecommendation(Long id) {
        AuthenticatedActor actor = SecurityConfig.currentActor();
        // Acquire policy epoch fence lock first (strict total lock order vs activatePolicy)
        policyEnforcementService.acquireEpochFenceLock();

        Recommendation rec = recommendationRepository.findById(id)
                .orElseThrow(() -> new EntityNotFoundException("Recommendation", String.valueOf(id)));

        List<Map<String, Object>> allocations = parseJsonList(rec.getAllocationsJson());
        if (allocations.isEmpty()) {
            throw new DomainInvariantException("Recommendation has no transfer allocations to reserve");
        }

        // Authoritative DB policy check on every source warehouse
        for (Map<String, Object> alloc : allocations) {
            String srcCode = String.valueOf(alloc.get("sourceWarehouseCode"));
            policyEnforcementService.assertOutboundAllowed(srcCode, "INTER_WAREHOUSE_TRANSFER", false);
        }

        // Idempotent if active reservations already exist for this recommendation
        List<InventoryReservation> existingActive = inventoryReservationRepository.findByRecommendationId(rec.getId()).stream()
                .filter(r -> ReservationStatus.ACTIVE.name().equals(r.getStatus()))
                .toList();
        if (!existingActive.isEmpty()) {
            return toRecommendationDto(rec);
        }

        // Sort allocations deterministically by source warehouseCode to prevent AB/BA deadlocks
        List<Map<String, Object>> sortedAllocs = new ArrayList<>(allocations);
        sortedAllocs.sort(Comparator.comparing(a -> String.valueOf(a.get("sourceWarehouseCode"))));

        Instant now = Instant.now();
        int legIdx = 0;
        int totalReserved = 0;
        for (Map<String, Object> alloc : sortedAllocs) {
            legIdx++;
            String srcCode = String.valueOf(alloc.get("sourceWarehouseCode"));
            String sku = alloc.containsKey("productSku") ? String.valueOf(alloc.get("productSku")) : rec.getProductSku();
            int qty = toInt(alloc.get("quantityCartons"), 0);
            if (qty <= 0) continue;

            InventoryItem src = inventoryItemRepository.findByWarehouseCodeAndProductSkuForUpdate(srcCode, sku)
                    .orElseThrow(() -> new ConflictOperationException("INSUFFICIENT_INVENTORY",
                            "No inventory item at source warehouse " + srcCode + " for " + sku));
            InventoryStockCalculator.assertTransferFeasible(
                    srcCode, sku,
                    src.getOnHandCartons(), src.getReservedCartons(), src.getSafetyStockCartons(),
                    qty, false
            );
            src.setReservedCartons(src.getReservedCartons() + qty);
            src.setUpdatedAt(now);
            inventoryItemRepository.save(src);

            String resCode = "RES-" + rec.getRecommendationCode() + "-" + legIdx + "-" + UUID.randomUUID().toString().substring(0, 4).toUpperCase();
            inventoryReservationRepository.save(new InventoryReservation(
                    resCode, rec.getId(), srcCode, sku, qty, ReservationStatus.ACTIVE.name(), now
            ));
            totalReserved += qty;
        }

        auditService.record("INVENTORY", "INVENTORY_RESERVED", "RECOMMENDATION", rec.getRecommendationCode(), Map.of(
                "reservedBy", actor.username(),
                "totalReservedCartons", totalReserved
        ));
        return toRecommendationDto(rec);
    }

    @Transactional
    public Map<String, Object> approveAndExecute(Long id, Long expectedVersion, String comment, String idempotencyKey) {
        AuthenticatedActor actor = SecurityConfig.currentActor();

        // 0. Strict total lock ordering: acquire policy_epoch_fence PESSIMISTIC_WRITE BEFORE any inventory locks
        policyEnforcementService.acquireEpochFenceLock();

        // Idempotent replay check
        if (idempotencyKey != null && !idempotencyKey.isBlank()) {
            Optional<Recommendation> existing = recommendationRepository.findByIdempotencyKey(idempotencyKey.trim());
            if (existing.isPresent()) {
                Recommendation replay = existing.get();
                if (replay.getId().equals(id) && RecommendationStatus.EXECUTED.name().equals(replay.getStatus())) {
                    return toRecommendationDto(replay);
                }
            }
        }

        Recommendation rec = recommendationRepository.findById(id)
                .orElseThrow(() -> new EntityNotFoundException("Recommendation", String.valueOf(id)));

        // 1. Audited RBAC + AI Self-Approval Guard
        try {
            ApprovalPolicyGuard.assertCanDecideRecommendation(
                    actor.username(), actor.role(), rec.getCreatedBy(), rec.isCreatedByAi()
            );
        } catch (ForbiddenOperationException ex) {
            metrics.recordForbiddenApproval();
            auditService.recordIsolated("SECURITY", "APPROVAL_FORBIDDEN", "RECOMMENDATION", rec.getRecommendationCode(),
                    Map.of("code", ex.getErrorCode(), "reason", ex.getMessage(), "attemptedBy", actor.username(), "role", actor.role()));
            throw ex;
        }

        // 2. Optimistic Concurrency Version Check
        if (expectedVersion != null && !expectedVersion.equals(rec.getVersion())) {
            throw new ConflictOperationException("VERSION_CONFLICT",
                    "Recommendation version mismatch: expected=" + expectedVersion + ", actual=" + rec.getVersion());
        }

        // 3. State Transition: PENDING_APPROVAL -> APPROVED
        RecommendationStatus current = RecommendationStatus.fromString(rec.getStatus());
        current.assertCanTransitionTo(RecommendationStatus.APPROVED);

        List<Map<String, Object>> allocations = parseJsonList(rec.getAllocationsJson());
        if (allocations.isEmpty()) {
            throw new DomainInvariantException("Recommendation has no transfer allocations to execute");
        }

        // 3.5. Authoritative Policy Enforcement (holding fence lock, reading DB directly — no cache, no admin override!)
        Map<String, ActivePolicySnapshot> blockedMap =
                policyEnforcementService.getBlockedWarehouseMap(true, "INTER_WAREHOUSE_TRANSFER");
        for (Map<String, Object> alloc : allocations) {
            String srcCode = String.valueOf(alloc.get("sourceWarehouseCode")).trim().toUpperCase(Locale.ROOT);
            ActivePolicySnapshot blockingPolicy = blockedMap.get(srcCode);
            if (blockingPolicy != null) {
                String reasonEn = "Approval blocked by mandatory outbound policy " + blockingPolicy.policyCode()
                        + " (v" + blockingPolicy.policyVersion() + ") on warehouse " + srcCode + ".";
                String reasonFa = "تایید پیشنهاد به دلیل فعال بودن قانون سازمانی ممنوعیت خروج کالا ("
                        + blockingPolicy.policyCode() + " نسخه " + blockingPolicy.policyVersion()
                        + ") برای انبار " + srcCode + " مسدود شد.";
                policyInvalidationHelper.invalidateRecommendationAndReleaseReservations(
                        rec.getId(),
                        reasonEn + " | " + reasonFa,
                        blockingPolicy.policyCode(),
                        srcCode,
                        actor.username(),
                        actor.role()
                );
                // This also emits isolated audit WAREHOUSE_OUTBOUND_BLOCKED and throws 422 PolicyViolationException
                policyEnforcementService.assertOutboundAllowed(srcCode, "INTER_WAREHOUSE_TRANSFER", false);
            }
        }
        // If previously invalidated and now no longer blocked, clear flag before executing
        if (rec.isPolicyInvalidated()) {
            rec.setPolicyInvalidated(false);
            rec.setPolicyInvalidationReason(null);
        }

        Instant now = Instant.now();
        rec.setStatus(RecommendationStatus.APPROVED.name());
        rec.setApprovedBy(actor.username());
        rec.setApprovedAt(now);
        rec.setUpdatedAt(now);
        if (idempotencyKey != null && !idempotencyKey.isBlank()) {
            rec.setIdempotencyKey(idempotencyKey.trim());
        }
        recommendationRepository.saveAndFlush(rec);

        approvalRecordRepository.save(new ApprovalRecord(
                rec.getId(), "APPROVED", actor.username(), actor.role(),
                comment != null ? comment : "Approved for execution", rec.getVersion(), now
        ));

        // 4. Transition: APPROVED -> EXECUTING
        RecommendationStatus.APPROVED.assertCanTransitionTo(RecommendationStatus.EXECUTING);
        rec.setStatus(RecommendationStatus.EXECUTING.name());
        rec.setUpdatedAt(now);
        recommendationRepository.saveAndFlush(rec);

        // 5. Load any existing pre-reservations for this recommendation (avoid double-counting)
        List<InventoryReservation> existingActiveReservations = inventoryReservationRepository.findByRecommendationId(rec.getId()).stream()
                .filter(r -> ReservationStatus.ACTIVE.name().equals(r.getStatus()))
                .collect(Collectors.toCollection(ArrayList::new));

        // Sort allocations deterministically by source warehouseCode to prevent AB/BA deadlocks
        List<Map<String, Object>> sortedAllocs = new ArrayList<>(allocations);
        sortedAllocs.sort(Comparator.comparing(a -> String.valueOf(a.get("sourceWarehouseCode"))));

        // Reserve & Execute each allocation atomically with conservation check
        List<String> createdShipments = new ArrayList<>();
        int legIdx = 0;
        for (Map<String, Object> alloc : sortedAllocs) {
            legIdx++;
            String srcCode = String.valueOf(alloc.get("sourceWarehouseCode"));
            String dstCode = alloc.containsKey("destinationWarehouseCode")
                    ? String.valueOf(alloc.get("destinationWarehouseCode"))
                    : rec.getDestinationWarehouseCode();
            String sku = alloc.containsKey("productSku")
                    ? String.valueOf(alloc.get("productSku"))
                    : rec.getProductSku();
            int qty = toInt(alloc.get("quantityCartons"), 0);

            InventoryItem src = inventoryItemRepository.findByWarehouseCodeAndProductSkuForUpdate(srcCode, sku)
                    .orElseThrow(() -> new ConflictOperationException("INSUFFICIENT_INVENTORY",
                            "No inventory item at source warehouse " + srcCode + " for " + sku));

            InventoryReservation reservation = existingActiveReservations.stream()
                    .filter(r -> srcCode.equalsIgnoreCase(r.getWarehouseCode()) && sku.equalsIgnoreCase(r.getProductSku()))
                    .findFirst()
                    .orElse(null);

            if (reservation != null) {
                existingActiveReservations.remove(reservation);
                int effectiveReserved = Math.max(0, src.getReservedCartons() - reservation.getReservedCartons());
                InventoryStockCalculator.assertTransferFeasible(
                        srcCode, sku,
                        src.getOnHandCartons(), effectiveReserved, src.getSafetyStockCartons(),
                        qty, false
                );
                if (qty != reservation.getReservedCartons()) {
                    src.setReservedCartons(effectiveReserved + qty);
                    inventoryItemRepository.save(src);
                    reservation.setReservedCartons(qty);
                }
            } else {
                InventoryStockCalculator.assertTransferFeasible(
                        srcCode, sku,
                        src.getOnHandCartons(), src.getReservedCartons(), src.getSafetyStockCartons(),
                        qty, false
                );
                // Create ACTIVE reservation
                src.setReservedCartons(src.getReservedCartons() + qty);
                inventoryItemRepository.save(src);

                String resCode = "RES-" + rec.getRecommendationCode() + "-" + legIdx + "-" + UUID.randomUUID().toString().substring(0, 4).toUpperCase();
                reservation = inventoryReservationRepository.save(new InventoryReservation(
                        resCode, rec.getId(), srcCode, sku, qty, ReservationStatus.ACTIVE.name(), now
                ));
            }

            // Lock destination inventory (create if missing)
            InventoryItem dst = inventoryItemRepository.findByWarehouseCodeAndProductSkuForUpdate(dstCode, sku)
                    .orElseGet(() -> inventoryItemRepository.save(
                            new InventoryItem(dstCode, sku, 0, 0, 0, 300, 600, 2.0, null, now)
                    ));

            int sourceBefore = src.getOnHandCartons();
            int destEffectiveBefore = dst.getOnHandCartons() + dst.getInboundCartons();

            // Consume reservation & deduct source on-hand, credit destination inbound
            src.setOnHandCartons(src.getOnHandCartons() - qty);
            src.setReservedCartons(src.getReservedCartons() - qty);
            src.setUpdatedAt(now);
            inventoryItemRepository.save(src);

            dst.setInboundCartons(dst.getInboundCartons() + qty);
            dst.setUpdatedAt(now);
            inventoryItemRepository.save(dst);

            InventoryStockCalculator.assertConservationAfterTransfer(
                    sourceBefore, destEffectiveBefore,
                    src.getOnHandCartons(), dst.getOnHandCartons() + dst.getInboundCartons(),
                    qty
            );

            reservation.setStatus(ReservationStatus.CONSUMED.name());
            reservation.setResolvedAt(now);
            inventoryReservationRepository.save(reservation);

            // Persist immutable InventoryMovement ledger rows
            String suffix = UUID.randomUUID().toString().substring(0, 6).toUpperCase();
            inventoryMovementRepository.save(new InventoryMovement(
                    "MOV-OUT-" + suffix, srcCode, sku, "TRANSFER_OUT", -qty, src.getOnHandCartons(), rec.getRecommendationCode(), now
            ));
            inventoryMovementRepository.save(new InventoryMovement(
                    "MOV-IN-" + suffix, dstCode, sku, "TRANSFER_IN", qty, dst.getOnHandCartons() + dst.getInboundCartons(), rec.getRecommendationCode(), now
            ));

            // Dispatch Shipment
            Warehouse srcWh = warehouseRepository.findByCode(srcCode).orElse(null);
            Warehouse dstWh = warehouseRepository.findByCode(dstCode).orElse(null);
            CorridorCatalog.Corridor corridor = CorridorCatalog.findOrEstimate(
                    srcCode, dstCode,
                    srcWh != null ? srcWh.getLatitude() : 35.68,
                    srcWh != null ? srcWh.getLongitude() : 51.38,
                    dstWh != null ? dstWh.getLatitude() : 36.26,
                    dstWh != null ? dstWh.getLongitude() : 59.61
            );
            long legCost = toLong(alloc.get("costToman"), corridor.costPerCartonToman() * qty);
            long costPerCarton = qty > 0 ? legCost / qty : corridor.costPerCartonToman();
            double transitHours = toDouble(alloc.get("transitHours"), corridor.transitHours());

            String vehicleCode = fleetVehicleRepository.findByCurrentWarehouseCode(srcCode).stream()
                    .findFirst().map(FleetVehicle::getVehicleCode).orElse(null);

            String shpCode = "SHP-" + rec.getRecommendationCode() + "-" + legIdx + "-" + UUID.randomUUID().toString().substring(0, 4).toUpperCase();
            shipmentRepository.save(new Shipment(
                    shpCode,
                    "INTER_WAREHOUSE_TRANSFER",
                    srcCode,
                    dstCode,
                    sku,
                    qty,
                    vehicleCode,
                    corridor.distanceKm(),
                    transitHours,
                    null,
                    0.0,
                    legCost,
                    costPerCarton,
                    "IN_TRANSIT",
                    false,
                    now,
                    null
            ));
            createdShipments.add(shpCode);
        }

        // 6. Transition: EXECUTING -> EXECUTED
        RecommendationStatus.EXECUTING.assertCanTransitionTo(RecommendationStatus.EXECUTED);
        rec.setStatus(RecommendationStatus.EXECUTED.name());
        rec.setExecutedAt(now);
        rec.setUpdatedAt(now);
        Recommendation executed = recommendationRepository.saveAndFlush(rec);

        approvalRecordRepository.save(new ApprovalRecord(
                executed.getId(), "EXECUTED", actor.username(), actor.role(),
                "Executed " + createdShipments.size() + " transfer shipment(s): " + String.join(", ", createdShipments),
                executed.getVersion(), now
        ));

        // 7. Re-evaluate destination open stockout alerts
        reevaluateDestinationAlerts(executed.getDestinationWarehouseCode(), executed.getProductSku(), now);

        // 8. Audit & Metrics
        metrics.recordApproved();
        metrics.recordTransferExecuted(createdShipments.size());
        auditService.record("APPROVAL", "RECOMMENDATION_APPROVED_AND_EXECUTED", "RECOMMENDATION", executed.getRecommendationCode(),
                Map.of(
                        "approvedBy", actor.username(),
                        "shipments", createdShipments,
                        "totalTransferCartons", executed.getTotalTransferCartons(),
                        "estimatedCostToman", executed.getEstimatedCostToman(),
                        "estimatedSavingsToman", executed.getEstimatedSavingsToman(),
                        "comment", comment != null ? comment : ""
                ));

        return toRecommendationDto(executed);
    }

    @Transactional
    public Map<String, Object> rejectRecommendation(Long id, Long expectedVersion, String reason) {
        AuthenticatedActor actor = SecurityConfig.currentActor();
        Recommendation rec = recommendationRepository.findById(id)
                .orElseThrow(() -> new EntityNotFoundException("Recommendation", String.valueOf(id)));

        try {
            ApprovalPolicyGuard.assertCanDecideRecommendation(
                    actor.username(), actor.role(), rec.getCreatedBy(), rec.isCreatedByAi()
            );
        } catch (ForbiddenOperationException ex) {
            metrics.recordForbiddenApproval();
            auditService.recordIsolated("SECURITY", "REJECTION_FORBIDDEN", "RECOMMENDATION", rec.getRecommendationCode(),
                    Map.of("code", ex.getErrorCode(), "reason", ex.getMessage(), "attemptedBy", actor.username(), "role", actor.role()));
            throw ex;
        }

        if (expectedVersion != null && !expectedVersion.equals(rec.getVersion())) {
            throw new ConflictOperationException("VERSION_CONFLICT",
                    "Recommendation version mismatch: expected=" + expectedVersion + ", actual=" + rec.getVersion());
        }

        RecommendationStatus current = RecommendationStatus.fromString(rec.getStatus());
        current.assertCanTransitionTo(RecommendationStatus.REJECTED);

        Instant now = Instant.now();
        String finalReason = (reason != null && !reason.isBlank()) ? reason.trim() : "Rejected by approver";
        rec.setStatus(RecommendationStatus.REJECTED.name());
        rec.setRejectionReason(finalReason);
        rec.setUpdatedAt(now);
        Recommendation saved = recommendationRepository.saveAndFlush(rec);

        approvalRecordRepository.save(new ApprovalRecord(
                saved.getId(), "REJECTED", actor.username(), actor.role(),
                finalReason, saved.getVersion(), now
        ));
        metrics.recordRejected();
        auditService.record("APPROVAL", "RECOMMENDATION_REJECTED", "RECOMMENDATION", saved.getRecommendationCode(),
                Map.of("rejectedBy", actor.username(), "reason", finalReason));

        return toRecommendationDto(saved);
    }

    private void reevaluateDestinationAlerts(String warehouseCode, String productSku, Instant now) {
        InventoryItem dst = inventoryItemRepository.findByWarehouseCodeAndProductSku(warehouseCode, productSku).orElse(null);
        if (dst == null) {
            return;
        }
        int predicted7d = demandForecastRepository
                .findFirstByWarehouseCodeAndProductSkuAndHorizonDaysOrderByCreatedAtDesc(warehouseCode, productSku, 7)
                .map(DemandForecast::getPredictedDemandCartons)
                .orElse(0);
        InventoryStockCalculator.RiskAssessment risk = InventoryStockCalculator.assessStockoutRisk(
                dst.getOnHandCartons(), dst.getReservedCartons(), dst.getInboundCartons(),
                dst.getSafetyStockCartons(), predicted7d
        );
        if (risk.projectedShortageCartons() == 0) {
            List<OperationalAlert> openAlerts = operationalAlertRepository
                    .findByWarehouseCodeAndProductSkuAndStatus(warehouseCode, productSku, "OPEN");
            for (OperationalAlert alert : openAlerts) {
                if ("STOCKOUT_RISK".equals(alert.getAlertType())) {
                    alert.setStatus("RESOLVED");
                    alert.setMetricValue(0.0);
                    alert.setResolvedAt(now);
                    operationalAlertRepository.save(alert);
                }
            }
        }
    }

    public Map<String, Object> toRecommendationDto(Recommendation rec) {
        List<Map<String, Object>> allocations = parseJsonList(rec.getAllocationsJson());
        List<Map<String, Object>> citations = parseJsonList(rec.getPolicyCitationsJson());

        String multiSourceSummary = allocations.stream()
                .map(a -> String.valueOf(a.get("sourceWarehouseCode")))
                .filter(s -> s != null && !s.isBlank() && !"null".equals(s))
                .distinct()
                .collect(Collectors.joining(","));
        if (multiSourceSummary.isBlank()) {
            multiSourceSummary = rec.getSourceWarehouseCode();
        }

        Map<String, Object> dto = new LinkedHashMap<>();
        dto.put("id", rec.getId());
        dto.put("recommendationCode", rec.getRecommendationCode());
        dto.put("recommendationType", rec.getRecommendationType());
        dto.put("status", rec.getStatus());
        dto.put("sourceWarehouseCode", multiSourceSummary);
        dto.put("destinationWarehouseCode", rec.getDestinationWarehouseCode());
        dto.put("productSku", rec.getProductSku());
        dto.put("totalTransferCartons", rec.getTotalTransferCartons());
        dto.put("estimatedCostToman", rec.getEstimatedCostToman());
        dto.put("baselineCostToman", rec.getBaselineCostToman());
        dto.put("estimatedSavingsToman", rec.getEstimatedSavingsToman());
        dto.put("scenarioCode", rec.getScenarioCode());
        dto.put("allocations", allocations);
        dto.put("rationaleEn", rec.getRationaleEn());
        dto.put("rationaleFa", rec.getRationaleFa());
        dto.put("policyCitations", citations);
        dto.put("policyEpochAtCreation", rec.getPolicyEpochAtCreation());
        dto.put("appliedPolicies", parseJsonList(rec.getAppliedPoliciesJson()));
        dto.put("policyInvalidated", rec.isPolicyInvalidated());
        dto.put("policyInvalidationReason", rec.getPolicyInvalidationReason());
        dto.put("unfulfilledShortageCartons", rec.getUnfulfilledShortageCartons());
        dto.put("feasibilityStatus", rec.getFeasibilityStatus());
        dto.put("createdBy", rec.getCreatedBy());
        dto.put("createdByAi", rec.isCreatedByAi());
        dto.put("approvedBy", rec.getApprovedBy());
        dto.put("approvedAt", rec.getApprovedAt() != null ? rec.getApprovedAt().toString() : null);
        dto.put("executedAt", rec.getExecutedAt() != null ? rec.getExecutedAt().toString() : null);
        dto.put("rejectionReason", rec.getRejectionReason());
        dto.put("version", rec.getVersion());
        dto.put("createdAt", rec.getCreatedAt().toString());
        return dto;
    }

    public Map<String, Object> toApprovalRecordDto(ApprovalRecord record) {
        Map<String, Object> dto = new LinkedHashMap<>();
        dto.put("id", record.getId());
        dto.put("recommendationId", record.getRecommendationId());
        dto.put("action", record.getAction());
        dto.put("actorUsername", record.getActorUsername());
        dto.put("actorRole", record.getActorRole());
        dto.put("comment", record.getComment());
        dto.put("recommendationVersion", record.getRecommendationVersion());
        dto.put("createdAt", record.getCreatedAt().toString());
        return dto;
    }

    @SuppressWarnings("unchecked")
    private List<Map<String, Object>> extractAllocations(Map<String, Object> payload) {
        Object raw = payload.get("allocations");
        if (raw instanceof List<?> list) {
            List<Map<String, Object>> result = new ArrayList<>();
            for (Object item : list) {
                if (item instanceof Map<?, ?> m) {
                    Map<String, Object> copy = new LinkedHashMap<>();
                    m.forEach((k, v) -> copy.put(String.valueOf(k), v));
                    result.add(copy);
                }
            }
            return result;
        }
        if (payload.containsKey("sourceWarehouseCode") && payload.containsKey("totalTransferCartons")) {
            Map<String, Object> single = new LinkedHashMap<>();
            single.put("sourceWarehouseCode", payload.get("sourceWarehouseCode"));
            single.put("destinationWarehouseCode", payload.get("destinationWarehouseCode"));
            single.put("productSku", payload.get("productSku"));
            single.put("quantityCartons", toInt(payload.get("totalTransferCartons"), 0));
            single.put("vehiclesUsed", Math.max(1, (int) Math.ceil(toInt(payload.get("totalTransferCartons"), 0) / 1000.0)));
            single.put("costToman", toLong(payload.get("estimatedCostToman"), 0L));
            single.put("transitHours", 9.5);
            return List.of(single);
        }
        return List.of();
    }

    private List<Map<String, Object>> parseJsonList(String json) {
        if (json == null || json.isBlank()) {
            return List.of();
        }
        try {
            return objectMapper.readValue(json, new TypeReference<>() {});
        } catch (Exception ex) {
            return List.of();
        }
    }

    private String toJson(Object obj) {
        try {
            return objectMapper.writeValueAsString(obj);
        } catch (Exception ex) {
            return "[]";
        }
    }

    private static String requireString(Map<String, Object> payload, String key) {
        Object val = payload.get(key);
        if (val == null || val.toString().isBlank()) {
            throw new DomainInvariantException("Missing required field: " + key);
        }
        return val.toString().trim();
    }

    private static int toInt(Object val, int def) {
        if (val instanceof Number n) return n.intValue();
        if (val != null) {
            try { return Integer.parseInt(val.toString().trim()); } catch (Exception ignored) {}
        }
        return def;
    }

    private static long toLong(Object val, long def) {
        if (val instanceof Number n) return n.longValue();
        if (val != null) {
            try { return Long.parseLong(val.toString().trim()); } catch (Exception ignored) {}
        }
        return def;
    }

    private static double toDouble(Object val, double def) {
        if (val instanceof Number n) return n.doubleValue();
        if (val != null) {
            try { return Double.parseDouble(val.toString().trim()); } catch (Exception ignored) {}
        }
        return def;
    }
}
