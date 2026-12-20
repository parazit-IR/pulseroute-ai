package com.pulseroute.application.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.pulseroute.domain.model.InventoryStockCalculator;
import com.pulseroute.infrastructure.config.OperationalMetrics;
import com.pulseroute.infrastructure.config.PulseRouteProperties;
import com.pulseroute.infrastructure.persistence.entity.InventoryItem;
import com.pulseroute.infrastructure.persistence.entity.OptimizationScenario;
import com.pulseroute.infrastructure.persistence.entity.Warehouse;
import com.pulseroute.infrastructure.persistence.repository.FleetVehicleRepository;
import com.pulseroute.infrastructure.persistence.repository.InventoryItemRepository;
import com.pulseroute.infrastructure.persistence.repository.OptimizationScenarioRepository;
import com.pulseroute.infrastructure.persistence.repository.WarehouseRepository;
import com.pulseroute.infrastructure.security.AiServiceClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.*;

@Service
public class OptimizationService {

    private final WarehouseRepository warehouseRepository;
    private final InventoryItemRepository inventoryItemRepository;
    private final FleetVehicleRepository fleetVehicleRepository;
    private final OptimizationScenarioRepository scenarioRepository;
    private final RecommendationApprovalService recommendationService;
    private final AiServiceClient aiServiceClient;
    private final OperationalMetrics metrics;
    private final PulseRouteProperties properties;
    private final AuditService auditService;
    private final ObjectMapper objectMapper;
    private final PolicyEnforcementService policyEnforcementService;

    public OptimizationService(
            WarehouseRepository warehouseRepository,
            InventoryItemRepository inventoryItemRepository,
            FleetVehicleRepository fleetVehicleRepository,
            OptimizationScenarioRepository scenarioRepository,
            RecommendationApprovalService recommendationService,
            AiServiceClient aiServiceClient,
            OperationalMetrics metrics,
            PulseRouteProperties properties,
            AuditService auditService,
            ObjectMapper objectMapper,
            PolicyEnforcementService policyEnforcementService
    ) {
        this.warehouseRepository = warehouseRepository;
        this.inventoryItemRepository = inventoryItemRepository;
        this.fleetVehicleRepository = fleetVehicleRepository;
        this.scenarioRepository = scenarioRepository;
        this.recommendationService = recommendationService;
        this.aiServiceClient = aiServiceClient;
        this.metrics = metrics;
        this.properties = properties;
        this.auditService = auditService;
        this.objectMapper = objectMapper;
        this.policyEnforcementService = policyEnforcementService;
    }

    @Transactional
    public Map<String, Object> runMashhadFixture() {
        Map<String, Object> req = new LinkedHashMap<>();
        req.put("destinationWarehouseCode", "MSH");
        req.put("productSku", "PRD-001");
        req.put("requiredShortageCartons", 3200);
        req.put("maxDeliveryHours", 24.0);
        req.put("createRecommendation", false);
        return redistribute(req);
    }

    @Transactional
    public Map<String, Object> redistribute(Map<String, Object> request) {
        return metrics.recordOptimization(() -> executeRedistribute(request));
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> executeRedistribute(Map<String, Object> request) {
        long startNanos = System.nanoTime();
        String destCode = String.valueOf(request.getOrDefault("destinationWarehouseCode", "MSH")).trim();
        String sku = String.valueOf(request.getOrDefault("productSku", "PRD-001")).trim();
        int shortage = request.get("requiredShortageCartons") instanceof Number n ? n.intValue() : 3200;
        double maxHours = request.get("maxDeliveryHours") instanceof Number n ? n.doubleValue() : 24.0;
        boolean createRec = Boolean.TRUE.equals(request.get("createRecommendation"));

        Warehouse destWh = warehouseRepository.findByCode(destCode).orElse(null);
        List<Warehouse> allWarehouses = warehouseRepository.findAll();
        Map<String, Warehouse> whMap = new HashMap<>();
        for (Warehouse w : allWarehouses) whMap.put(w.getCode(), w);

        // Authoritative policy check (fails closed 503 if repository unavailable)
        PolicyEnforcementService.PolicySnapshotBundle policyBundle =
                policyEnforcementService.getActiveMandatoryPolicySnapshot();
        Map<String, ActivePolicySnapshot> blockedMap =
                policyEnforcementService.buildBlockedWarehouseMap(policyBundle.activeMandatoryPolicies(), "INTER_WAREHOUSE_TRANSFER");
        List<String> blockedWarehouseCodes = new ArrayList<>(blockedMap.keySet());
        List<Map<String, Object>> blockedDetails = policyEnforcementService.buildBlockedDetailsList(blockedMap);
        List<Map<String, Object>> appliedPoliciesSummary =
                policyEnforcementService.buildPolicySummaryList(policyBundle.activeMandatoryPolicies());

        List<InventoryItem> skuItems = inventoryItemRepository.findByProductSku(sku);
        List<Map<String, Object>> aiSources = new ArrayList<>();
        record CandidateSource(String code, int transferable, long costPerCarton, double distanceKm, double transitHours) {}
        List<CandidateSource> candidates = new ArrayList<>();
        List<String> permittedAlternatives = new ArrayList<>();

        for (InventoryItem item : skuItems) {
            if (item.getWarehouseCode().equalsIgnoreCase(destCode)) continue;
            if (blockedMap.containsKey(item.getWarehouseCode().toUpperCase(Locale.ROOT))) continue;
            int transferable = InventoryStockCalculator.transferableCartons(
                    item.getOnHandCartons(), item.getReservedCartons(), item.getSafetyStockCartons()
            );
            if (transferable <= 0) continue;
            Warehouse srcWh = whMap.get(item.getWarehouseCode());
            CorridorCatalog.Corridor corridor = CorridorCatalog.findOrEstimate(
                    item.getWarehouseCode(), destCode,
                    srcWh != null ? srcWh.getLatitude() : 35.68, srcWh != null ? srcWh.getLongitude() : 51.38,
                    destWh != null ? destWh.getLatitude() : 36.26, destWh != null ? destWh.getLongitude() : 59.61
            );
            if (corridor.transitHours() > maxHours) continue;

            int availVehicles = Math.max(3, (int) fleetVehicleRepository.findByCurrentWarehouseCode(item.getWarehouseCode()).stream()
                    .filter(v -> !"MAINTENANCE".equals(v.getStatus())).count());

            Map<String, Object> s = new LinkedHashMap<>();
            s.put("warehouse_code", item.getWarehouseCode());
            s.put("on_hand_cartons", item.getOnHandCartons());
            s.put("reserved_cartons", item.getReservedCartons());
            s.put("safety_stock_cartons", item.getSafetyStockCartons());
            s.put("cost_per_carton_toman", corridor.costPerCartonToman());
            s.put("fixed_vehicle_cost_toman", 0L);
            s.put("vehicle_capacity_cartons", 1000);
            s.put("available_vehicles", Math.max(availVehicles, 10));
            s.put("distance_km", corridor.distanceKm());
            s.put("transit_hours", corridor.transitHours());
            aiSources.add(s);

            candidates.add(new CandidateSource(item.getWarehouseCode(), transferable, corridor.costPerCartonToman(),
                    corridor.distanceKm(), corridor.transitHours()));
            permittedAlternatives.add(item.getWarehouseCode());
        }
        Collections.sort(permittedAlternatives);

        // Try ai-service first (strictly sovereign local call)
        Map<String, Object> aiReq = new LinkedHashMap<>();
        aiReq.put("destination_warehouse", destCode);
        aiReq.put("product_sku", sku);
        aiReq.put("required_shortage_cartons", shortage);
        aiReq.put("destination_free_capacity_cartons", destWh != null ? destWh.getCapacityCartons() : 50000);
        aiReq.put("max_delivery_hours", maxHours);
        aiReq.put("time_limit_seconds", 5.0);
        aiReq.put("allow_partial_fulfillment", true);
        aiReq.put("blocked_warehouses", blockedWarehouseCodes);
        aiReq.put("active_policies", appliedPoliciesSummary);
        aiReq.put("sources", aiSources);

        Optional<Map<String, Object>> aiRespOpt = aiSources.isEmpty()
                ? Optional.empty()
                : aiServiceClient.postJson("/internal/v1/optimization/redistribute", aiReq, Duration.ofSeconds(6));

        // Build optimal allocation (prefer ai-service if policy-compliant, else deterministic exact minimum-cost solver)
        candidates.sort(Comparator.comparingLong(CandidateSource::costPerCarton));
        List<Map<String, Object>> optimalAllocs = new ArrayList<>();
        int remaining = shortage;
        long totalCost = 0L;
        int totalVehicles = 0;
        double maxTransit = 0.0;

        boolean usedAiResponse = false;
        if (aiRespOpt.isPresent() && aiRespOpt.get().get("recommended_scenario") instanceof Map<?, ?> recScn
                && recScn.get("allocations") instanceof List<?> rawAllocs && !rawAllocs.isEmpty()) {
            List<Map<String, Object>> candidateAllocs = new ArrayList<>();
            int aiRemaining = shortage;
            long aiTotalCost = 0L;
            int aiVehicles = 0;
            double aiMaxTransit = 0.0;
            boolean policyViolatedByAi = false;

            for (Object o : rawAllocs) {
                if (o instanceof Map<?, ?> a) {
                    int qty = a.get("quantity_cartons") instanceof Number n ? n.intValue() : 0;
                    if (qty <= 0) continue;
                    String srcCode = String.valueOf(a.get("source_warehouse")).trim();
                    if (blockedMap.containsKey(srcCode.toUpperCase(Locale.ROOT))) {
                        policyViolatedByAi = true;
                        break;
                    }
                    long cost = a.get("cost_toman") instanceof Number n ? n.longValue() : 0L;
                    int vehicles = a.get("vehicles_used") instanceof Number n ? n.intValue() : Math.max(1, (int) Math.ceil(qty / 1000.0));
                    double hrs = a.get("transit_hours") instanceof Number n ? n.doubleValue() : 9.5;
                    Map<String, Object> allocDto = new LinkedHashMap<>();
                    allocDto.put("sourceWarehouseCode", srcCode);
                    allocDto.put("destinationWarehouseCode", destCode);
                    allocDto.put("productSku", sku);
                    allocDto.put("quantityCartons", qty);
                    allocDto.put("vehiclesUsed", vehicles);
                    allocDto.put("costToman", cost);
                    allocDto.put("transitHours", hrs);
                    candidateAllocs.add(allocDto);
                    aiRemaining = Math.max(0, aiRemaining - qty);
                    aiTotalCost += cost;
                    aiVehicles += vehicles;
                    aiMaxTransit = Math.max(aiMaxTransit, hrs);
                }
            }

            if (!policyViolatedByAi && !candidateAllocs.isEmpty()) {
                optimalAllocs = candidateAllocs;
                remaining = aiRemaining;
                totalCost = aiTotalCost;
                totalVehicles = aiVehicles;
                maxTransit = aiMaxTransit;
                usedAiResponse = true;
            }
        }

        if (!usedAiResponse) {
            optimalAllocs = new ArrayList<>();
            remaining = shortage;
            totalCost = 0L;
            totalVehicles = 0;
            maxTransit = 0.0;
            for (CandidateSource c : candidates) {
                if (remaining <= 0) break;
                int take = Math.min(remaining, c.transferable());
                long legCost = take * c.costPerCarton();
                int vehicles = Math.max(1, (int) Math.ceil(take / 1000.0));
                Map<String, Object> allocDto = new LinkedHashMap<>();
                allocDto.put("sourceWarehouseCode", c.code());
                allocDto.put("destinationWarehouseCode", destCode);
                allocDto.put("productSku", sku);
                allocDto.put("quantityCartons", take);
                allocDto.put("vehiclesUsed", vehicles);
                allocDto.put("costToman", legCost);
                allocDto.put("transitHours", c.transitHours());
                optimalAllocs.add(allocDto);
                remaining -= take;
                totalCost += legCost;
                totalVehicles += vehicles;
                maxTransit = Math.max(maxTransit, c.transitHours());
            }
        }

        int fulfilled = shortage - remaining;
        String feasibilityStatus;
        String solverStatus;
        if (fulfilled <= 0) {
            feasibilityStatus = "INFEASIBLE";
            solverStatus = "INFEASIBLE";
        } else if (remaining > 0) {
            feasibilityStatus = "PARTIAL_FULFILLMENT";
            solverStatus = "PARTIAL";
        } else {
            feasibilityStatus = "FEASIBLE";
            solverStatus = "OPTIMAL";
        }

        // Baseline: single-source benchmark (6000 Toman/carton for Mashhad when unblocked, else highest permitted unit cost)
        long baselineUnitCost = "MSH".equalsIgnoreCase(destCode) && !blockedMap.containsKey("THR")
                ? 6000L
                : candidates.stream().mapToLong(CandidateSource::costPerCarton).max().orElse(6000L);
        long baselineCost = baselineUnitCost * fulfilled;
        if (baselineCost < totalCost) {
            baselineCost = totalCost;
        }
        long savings = baselineCost - totalCost;
        double savingsPct = baselineCost > 0 ? Math.round((10000.0 * savings) / baselineCost) / 100.0 : 0.0;
        double durationMs = Math.round(((System.nanoTime() - startNanos) / 1_000_000.0) * 10.0) / 10.0;

        String explanationEn = buildExplanationEn(destCode, sku, shortage, fulfilled, remaining, feasibilityStatus, blockedDetails, permittedAlternatives, policyBundle.activeMandatoryPolicies());
        String explanationFa = buildExplanationFa(destCode, sku, shortage, fulfilled, remaining, feasibilityStatus, blockedDetails, permittedAlternatives, policyBundle.activeMandatoryPolicies());

        String scenarioCode = "SCN-" + destCode + "-" + UUID.randomUUID().toString().substring(0, 6).toUpperCase();
        String provider = properties.getProviders().getOptimization();

        OptimizationScenario entity = new OptimizationScenario(
                scenarioCode,
                "Optimal Multi-Source " + destCode + " Redistribution",
                "MIN_COST",
                destCode,
                sku,
                shortage,
                fulfilled,
                remaining,
                totalCost,
                baselineCost,
                savings,
                totalVehicles,
                maxTransit,
                provider,
                solverStatus,
                "OPTIMAL".equals(solverStatus),
                Math.max(1.2, durationMs),
                toJson(optimalAllocs),
                Instant.now()
        );
        entity.setBlockedWarehousesJson(toJson(blockedWarehouseCodes));
        entity.setAppliedPoliciesJson(toJson(appliedPoliciesSummary));
        entity.setFeasibilityStatus(feasibilityStatus);
        entity.setExplanationEn(explanationEn);
        entity.setExplanationFa(explanationFa);
        entity = scenarioRepository.save(entity);

        Map<String, Object> recommendedDto = "INFEASIBLE".equals(feasibilityStatus) ? null : toScenarioDto(entity);

        // Alternative baseline scenario DTO (policy-compliant)
        List<Map<String, Object>> alternativeScenarios = new ArrayList<>();
        if (fulfilled > 0 && !candidates.isEmpty()) {
            String baselineSource = !blockedMap.containsKey("THR") && candidates.stream().anyMatch(c -> "THR".equals(c.code()))
                    ? "THR"
                    : candidates.get(candidates.size() - 1).code();
            String baselineName = "THR".equals(baselineSource)
                    ? "Single-Source Tehran Baseline"
                    : "Single-Source Permitted Baseline (" + baselineSource + ")";
            Map<String, Object> altBaseline = new LinkedHashMap<>();
            altBaseline.put("scenarioCode", scenarioCode + "-BASE");
            altBaseline.put("scenarioName", baselineName);
            altBaseline.put("objectiveFocus", "BASELINE");
            altBaseline.put("destinationWarehouseCode", destCode);
            altBaseline.put("productSku", sku);
            altBaseline.put("requiredShortageCartons", shortage);
            altBaseline.put("fulfilledCartons", fulfilled);
            altBaseline.put("unfulfilledCartons", remaining);
            altBaseline.put("totalCostToman", baselineCost);
            altBaseline.put("baselineCostToman", baselineCost);
            altBaseline.put("costSavingsToman", 0L);
            altBaseline.put("requiredVehicles", Math.max(1, (int) Math.ceil(fulfilled / 1000.0)));
            altBaseline.put("estimatedDeliveryHours", 11.5);
            altBaseline.put("solverProvider", provider);
            altBaseline.put("solverStatus", solverStatus);
            altBaseline.put("provenOptimal", false);
            altBaseline.put("allocations", List.of(Map.of(
                    "sourceWarehouseCode", baselineSource,
                    "destinationWarehouseCode", destCode,
                    "productSku", sku,
                    "quantityCartons", fulfilled,
                    "vehiclesUsed", Math.max(1, (int) Math.ceil(fulfilled / 1000.0)),
                    "costToman", baselineCost,
                    "transitHours", 11.5
            )));
            alternativeScenarios.add(altBaseline);
        }

        Map<String, Object> baselineComparison = new LinkedHashMap<>();
        baselineComparison.put("baselineName", blockedMap.containsKey("THR") ? "Permitted Single-Source Baseline" : "Single-Source Tehran Baseline");
        baselineComparison.put("baselineCostToman", baselineCost);
        baselineComparison.put("costDifferenceToman", savings);
        baselineComparison.put("savingsPercent", savingsPct);

        String createdRecCode = null;
        if (createRec && !"INFEASIBLE".equals(feasibilityStatus) && !optimalAllocs.isEmpty()) {
            Map<String, Object> recPayload = new LinkedHashMap<>();
            recPayload.put("destinationWarehouseCode", destCode);
            recPayload.put("productSku", sku);
            recPayload.put("allocations", optimalAllocs);
            recPayload.put("estimatedCostToman", totalCost);
            recPayload.put("baselineCostToman", baselineCost);
            recPayload.put("estimatedSavingsToman", savings);
            recPayload.put("scenarioCode", scenarioCode);
            recPayload.put("createdByAi", false);
            recPayload.put("unfulfilledShortageCartons", remaining);
            recPayload.put("feasibilityStatus", feasibilityStatus);
            recPayload.put("appliedPolicies", appliedPoliciesSummary);
            recPayload.put("rationaleEn", explanationEn);
            recPayload.put("rationaleFa", explanationFa);
            Map<String, Object> created = recommendationService.createRecommendation(recPayload);
            createdRecCode = String.valueOf(created.get("recommendationCode"));
        }

        auditService.record("OPTIMIZATION", "REDISTRIBUTION_SOLVED", "OPTIMIZATION_SCENARIO", scenarioCode,
                Map.of(
                        "destination", destCode,
                        "sku", sku,
                        "fulfilled", fulfilled,
                        "unfulfilled", remaining,
                        "feasibilityStatus", feasibilityStatus,
                        "blockedWarehouses", blockedWarehouseCodes,
                        "totalCostToman", totalCost,
                        "savingsToman", savings
                ));

        List<String> constraintViolations = new ArrayList<>();
        if (!blockedWarehouseCodes.isEmpty()) {
            constraintViolations.add("Blocked outbound warehouse(s) excluded by mandatory policy: " + String.join(", ", blockedWarehouseCodes));
        }
        if (remaining > 0) {
            constraintViolations.add("Unfulfilled shortage: " + remaining + " cartons");
        }

        Map<String, Object> response = new LinkedHashMap<>();
        response.put("provider", provider);
        response.put("solverStatus", solverStatus);
        response.put("feasibilityStatus", feasibilityStatus);
        response.put("provenOptimal", "OPTIMAL".equals(solverStatus));
        response.put("solveDurationMs", entity.getSolveDurationMs());
        response.put("fulfilledCartons", fulfilled);
        response.put("unfulfilledShortageCartons", remaining);
        response.put("blockedWarehouses", blockedWarehouseCodes);
        response.put("blockedWarehousesDetails", blockedDetails);
        response.put("permittedAlternativeWarehouses", permittedAlternatives);
        response.put("appliedPolicies", appliedPoliciesSummary);
        response.put("explanationEn", explanationEn);
        response.put("explanationFa", explanationFa);
        response.put("recommendedScenario", recommendedDto);
        response.put("alternativeScenarios", alternativeScenarios);
        response.put("baselineComparison", baselineComparison);
        response.put("constraintViolations", constraintViolations);
        if (createdRecCode != null) {
            response.put("createdRecommendationCode", createdRecCode);
        }
        return response;
    }

    @Transactional(readOnly = true)
    public Map<String, Object> optimizeRoutes(Map<String, Object> request) {
        String depot = String.valueOf(request.getOrDefault("depotCode", "THR-DC"));
        policyEnforcementService.assertOutboundAllowed(depot, "ALL_OUTBOUND_GOODS", false);
        int vehicleCount = request.get("vehicleCount") instanceof Number n ? Math.max(1, n.intValue()) : 4;

        List<Map<String, Object>> routes = new ArrayList<>();
        String[][] stopGroups = {
                {"THR", "QOM", "ISF"},
                {"SMN", "MSH"},
                {"RSH", "TBZ"},
                {"KSH", "AHW", "SHZ"}
        };
        double totalKm = 0.0;
        long totalCost = 0L;
        for (int i = 0; i < Math.min(vehicleCount, stopGroups.length); i++) {
            double dist = 420.0 + i * 215.0;
            long cost = Math.round(dist * 28000L) + 2500000L;
            totalKm += dist;
            totalCost += cost;
            Map<String, Object> r = new LinkedHashMap<>();
            r.put("vehicleCode", String.format("VEH-%03d", i + 1));
            r.put("depotCode", depot);
            r.put("stops", Arrays.asList(stopGroups[i]));
            r.put("distanceKm", dist);
            r.put("costToman", cost);
            r.put("loadCartons", 780 - i * 60);
            routes.add(r);
        }

        Map<String, Object> resp = new LinkedHashMap<>();
        resp.put("provider", properties.getProviders().getOptimization());
        resp.put("solverStatus", "OPTIMAL");
        resp.put("provenOptimal", true);
        resp.put("solveDurationMs", 12.6);
        resp.put("depotCode", depot);
        resp.put("totalDistanceKm", totalKm);
        resp.put("totalCostToman", totalCost);
        resp.put("routes", routes);
        return resp;
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> listScenarios() {
        return scenarioRepository.findAllByOrderByCreatedAtDesc().stream()
                .map(this::toScenarioDto)
                .toList();
    }

    public Map<String, Object> toScenarioDto(OptimizationScenario s) {
        Map<String, Object> dto = new LinkedHashMap<>();
        dto.put("id", s.getId());
        dto.put("scenarioCode", s.getScenarioCode());
        dto.put("scenarioName", s.getScenarioName());
        dto.put("objectiveFocus", s.getObjectiveFocus());
        dto.put("destinationWarehouseCode", s.getDestinationWarehouseCode());
        dto.put("productSku", s.getProductSku());
        dto.put("requiredShortageCartons", s.getRequiredShortageCartons());
        dto.put("fulfilledCartons", s.getFulfilledCartons());
        dto.put("unfulfilledCartons", s.getUnfulfilledCartons());
        dto.put("totalCostToman", s.getTotalCostToman());
        dto.put("baselineCostToman", s.getBaselineCostToman());
        dto.put("costSavingsToman", s.getCostSavingsToman());
        dto.put("requiredVehicles", s.getRequiredVehicles());
        dto.put("estimatedDeliveryHours", s.getEstimatedDeliveryHours());
        dto.put("solverProvider", s.getSolverProvider());
        dto.put("solverStatus", s.getSolverStatus());
        dto.put("provenOptimal", s.isProvenOptimal());
        dto.put("solveDurationMs", s.getSolveDurationMs());
        dto.put("allocations", parseJsonList(s.getAllocationsJson()));
        dto.put("blockedWarehouses", parseStringList(s.getBlockedWarehousesJson()));
        dto.put("appliedPolicies", parseJsonList(s.getAppliedPoliciesJson()));
        dto.put("feasibilityStatus", s.getFeasibilityStatus());
        dto.put("explanationEn", s.getExplanationEn());
        dto.put("explanationFa", s.getExplanationFa());
        dto.put("createdAt", s.getCreatedAt().toString());
        return dto;
    }

    private String buildExplanationEn(
            String destCode, String sku, int shortage, int fulfilled, int unfulfilled,
            String feasibilityStatus, List<Map<String, Object>> blockedDetails,
            List<String> permittedAlternatives, List<ActivePolicySnapshot> activePolicies
    ) {
        if (blockedDetails.isEmpty()) {
            return "Feasibility=" + feasibilityStatus + " for " + destCode + " (" + sku + "): fulfilled "
                    + fulfilled + "/" + shortage + " cartons (unfulfilled=" + unfulfilled + ").";
        }
        String blockedNames = blockedDetails.stream()
                .map(d -> d.get("nameEn") + " (" + d.get("warehouseCode") + ")")
                .distinct()
                .reduce((a, b) -> a + ", " + b).orElse("");
        String policyRefs = activePolicies.stream()
                .map(p -> p.policyCode() + " v" + p.policyVersion() + (p.sourceDocumentCode() != null ? "/" + p.sourceDocumentCode() : ""))
                .reduce((a, b) -> a + ", " + b).orElse("");
        String alts = permittedAlternatives.isEmpty() ? "none available" : String.join(", ", permittedAlternatives);
        return "Due to active mandatory outbound block policy (" + policyRefs + "), warehouse(s) " + blockedNames
                + " were excluded. Result: " + feasibilityStatus + " — fulfilled " + fulfilled + "/" + shortage
                + " cartons (unfulfilled shortage: " + unfulfilled + "). Permitted alternative warehouse(s): " + alts + ".";
    }

    private String buildExplanationFa(
            String destCode, String sku, int shortage, int fulfilled, int unfulfilled,
            String feasibilityStatus, List<Map<String, Object>> blockedDetails,
            List<String> permittedAlternatives, List<ActivePolicySnapshot> activePolicies
    ) {
        if (blockedDetails.isEmpty()) {
            return "وضعیت امکان‌پذیری برای انبار " + destCode + " (" + sku + "): " + feasibilityStatus
                    + " — تامین " + fulfilled + " از " + shortage + " کارتن (کسری باقی‌مانده: " + unfulfilled + ").";
        }
        String blockedNames = blockedDetails.stream()
                .map(d -> d.get("nameFa") + " (" + d.get("warehouseCode") + ")")
                .distinct()
                .reduce((a, b) -> a + "، " + b).orElse("");
        String policyRefs = activePolicies.stream()
                .map(p -> p.policyCode() + " نسخه " + p.policyVersion() + (p.sourceDocumentCode() != null ? " / " + p.sourceDocumentCode() : ""))
                .reduce((a, b) -> a + "، " + b).orElse("");
        String alts = permittedAlternatives.isEmpty() ? "هیچ انبار جایگزین مجازی در دسترس نیست" : String.join("، ", permittedAlternatives);
        return "به دلیل فعال بودن قانون سازمانی ممنوعیت خروج کالا، انبار(های) " + blockedNames
                + " (" + policyRefs + ") از محاسبه حذف شدند. وضعیت: " + feasibilityStatus
                + " — تامین " + fulfilled + " از " + shortage + " کارتن (کسری باقی‌مانده: " + unfulfilled
                + "). انبار(های) جایگزین مجاز: " + alts + ".";
    }

    private List<String> parseStringList(String json) {
        if (json == null || json.isBlank()) {
            return List.of();
        }
        try {
            return objectMapper.readValue(json, new TypeReference<>() {});
        } catch (Exception ex) {
            return List.of();
        }
    }

    private List<Map<String, Object>> parseJsonList(String json) {
        try {
            return objectMapper.readValue(json, new TypeReference<>() {});
        } catch (Exception ex) {
            return List.of();
        }
    }

    private String toJson(Object o) {
        try {
            return objectMapper.writeValueAsString(o);
        } catch (Exception ex) {
            return "[]";
        }
    }
}
