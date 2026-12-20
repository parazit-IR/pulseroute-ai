package com.pulseroute.application.service;

import com.pulseroute.domain.model.ReservationStatus;
import com.pulseroute.infrastructure.persistence.entity.ApprovalRecord;
import com.pulseroute.infrastructure.persistence.entity.InventoryReservation;
import com.pulseroute.infrastructure.persistence.entity.Recommendation;
import com.pulseroute.infrastructure.persistence.repository.ApprovalRecordRepository;
import com.pulseroute.infrastructure.persistence.repository.InventoryItemRepository;
import com.pulseroute.infrastructure.persistence.repository.InventoryReservationRepository;
import com.pulseroute.infrastructure.persistence.repository.RecommendationRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

@Service
public class PolicyInvalidationHelper {

    private final RecommendationRepository recommendationRepository;
    private final InventoryReservationRepository inventoryReservationRepository;
    private final InventoryItemRepository inventoryItemRepository;
    private final ApprovalRecordRepository approvalRecordRepository;
    private final AuditService auditService;

    public PolicyInvalidationHelper(
            RecommendationRepository recommendationRepository,
            InventoryReservationRepository inventoryReservationRepository,
            InventoryItemRepository inventoryItemRepository,
            ApprovalRecordRepository approvalRecordRepository,
            AuditService auditService
    ) {
        this.recommendationRepository = recommendationRepository;
        this.inventoryReservationRepository = inventoryReservationRepository;
        this.inventoryItemRepository = inventoryItemRepository;
        this.approvalRecordRepository = approvalRecordRepository;
        this.auditService = auditService;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void invalidateRecommendationAndReleaseReservations(
            Long recommendationId,
            String reason,
            String policyCode,
            String warehouseCode,
            String actorUsername,
            String actorRole
    ) {
        Recommendation rec = recommendationRepository.findById(recommendationId).orElse(null);
        if (rec == null) {
            return;
        }
        Instant now = Instant.now();
        int releasedCartons = releaseReservationsInternal(rec.getId(), now);

        rec.setPolicyInvalidated(true);
        rec.setPolicyInvalidationReason(reason);
        rec.setUpdatedAt(now);
        Recommendation saved = recommendationRepository.saveAndFlush(rec);

        approvalRecordRepository.save(new ApprovalRecord(
                saved.getId(),
                "POLICY_INVALIDATED",
                actorUsername,
                actorRole,
                reason,
                saved.getVersion(),
                now
        ));
        auditService.record("POLICY", "APPROVAL_BLOCKED_BY_POLICY", "RECOMMENDATION", saved.getRecommendationCode(), Map.of(
                "policyCode", policyCode != null ? policyCode : "",
                "warehouseCode", warehouseCode != null ? warehouseCode : "",
                "releasedCartons", releasedCartons,
                "reason", reason
        ));
    }

    public int releaseReservationsInternal(Long recommendationId, Instant now) {
        List<InventoryReservation> active = inventoryReservationRepository.findByRecommendationId(recommendationId).stream()
                .filter(r -> ReservationStatus.ACTIVE.name().equals(r.getStatus()))
                .sorted(Comparator.comparing(InventoryReservation::getWarehouseCode)
                        .thenComparing(InventoryReservation::getProductSku))
                .toList();
        int totalReleased = 0;
        for (InventoryReservation res : active) {
            inventoryItemRepository.findByWarehouseCodeAndProductSkuForUpdate(res.getWarehouseCode(), res.getProductSku())
                    .ifPresent(inv -> {
                        inv.setReservedCartons(Math.max(0, inv.getReservedCartons() - res.getReservedCartons()));
                        inv.setUpdatedAt(now);
                        inventoryItemRepository.save(inv);
                    });
            res.setStatus(ReservationStatus.RELEASED.name());
            res.setResolvedAt(now);
            inventoryReservationRepository.save(res);
            totalReleased += res.getReservedCartons();
        }
        return totalReleased;
    }
}
