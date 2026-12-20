package com.pulseroute.infrastructure.persistence.entity;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "recommendations")
public class Recommendation {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "recommendation_code", length = 64, nullable = false, unique = true)
    private String recommendationCode;

    @Column(name = "recommendation_type", length = 40, nullable = false)
    private String recommendationType;

    @Column(name = "status", length = 32, nullable = false)
    private String status;

    // Note: in V1 SQL, source_warehouse_code REFERENCES warehouses(code), so single warehouse code
    // (or primary source code when multi-source; DTO formats multi-source summary from allocations!)
    @Column(name = "source_warehouse_code", length = 32)
    private String sourceWarehouseCode;

    @Column(name = "destination_warehouse_code", length = 32, nullable = false)
    private String destinationWarehouseCode;

    @Column(name = "product_sku", length = 32, nullable = false)
    private String productSku;

    @Column(name = "total_transfer_cartons", nullable = false)
    private int totalTransferCartons;

    @Column(name = "estimated_cost_toman", nullable = false)
    private long estimatedCostToman;

    @Column(name = "baseline_cost_toman", nullable = false)
    private long baselineCostToman = 0L;

    @Column(name = "estimated_savings_toman", nullable = false)
    private long estimatedSavingsToman = 0L;

    @Column(name = "scenario_code", length = 64)
    private String scenarioCode;

    @Column(name = "allocations_json", columnDefinition = "TEXT", nullable = false)
    private String allocationsJson;

    @Column(name = "rationale_en", columnDefinition = "TEXT", nullable = false)
    private String rationaleEn;

    @Column(name = "rationale_fa", columnDefinition = "TEXT", nullable = false)
    private String rationaleFa;

    @Column(name = "policy_citations_json", columnDefinition = "TEXT", nullable = false)
    private String policyCitationsJson = "[]";

    @Column(name = "policy_epoch_at_creation", nullable = false)
    private long policyEpochAtCreation = 0L;

    @Column(name = "applied_policies_json", columnDefinition = "TEXT", nullable = false)
    private String appliedPoliciesJson = "[]";

    @Column(name = "policy_invalidated", nullable = false)
    private boolean policyInvalidated = false;

    @Column(name = "policy_invalidation_reason", columnDefinition = "TEXT")
    private String policyInvalidationReason;

    @Column(name = "unfulfilled_shortage_cartons", nullable = false)
    private int unfulfilledShortageCartons = 0;

    @Column(name = "feasibility_status", length = 32, nullable = false)
    private String feasibilityStatus = "FEASIBLE";

    @Column(name = "created_by", length = 64, nullable = false)
    private String createdBy;

    @Column(name = "created_by_ai", nullable = false)
    private boolean createdByAi = false;

    @Column(name = "approved_by", length = 64)
    private String approvedBy;

    @Column(name = "approved_at")
    private Instant approvedAt;

    @Column(name = "executed_at")
    private Instant executedAt;

    @Column(name = "rejection_reason", columnDefinition = "TEXT")
    private String rejectionReason;

    @Column(name = "failure_reason", columnDefinition = "TEXT")
    private String failureReason;

    @Column(name = "idempotency_key", length = 128, unique = true)
    private String idempotencyKey;

    @Version
    @Column(name = "version", nullable = false)
    private Long version = 0L;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt = Instant.now();

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt = Instant.now();

    public Recommendation() {
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getRecommendationCode() { return recommendationCode; }
    public void setRecommendationCode(String recommendationCode) { this.recommendationCode = recommendationCode; }
    public String getRecommendationType() { return recommendationType; }
    public void setRecommendationType(String recommendationType) { this.recommendationType = recommendationType; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public String getSourceWarehouseCode() { return sourceWarehouseCode; }
    public void setSourceWarehouseCode(String sourceWarehouseCode) { this.sourceWarehouseCode = sourceWarehouseCode; }
    public String getDestinationWarehouseCode() { return destinationWarehouseCode; }
    public void setDestinationWarehouseCode(String destinationWarehouseCode) { this.destinationWarehouseCode = destinationWarehouseCode; }
    public String getProductSku() { return productSku; }
    public void setProductSku(String productSku) { this.productSku = productSku; }
    public int getTotalTransferCartons() { return totalTransferCartons; }
    public void setTotalTransferCartons(int totalTransferCartons) { this.totalTransferCartons = totalTransferCartons; }
    public long getEstimatedCostToman() { return estimatedCostToman; }
    public void setEstimatedCostToman(long estimatedCostToman) { this.estimatedCostToman = estimatedCostToman; }
    public long getBaselineCostToman() { return baselineCostToman; }
    public void setBaselineCostToman(long baselineCostToman) { this.baselineCostToman = baselineCostToman; }
    public long getEstimatedSavingsToman() { return estimatedSavingsToman; }
    public void setEstimatedSavingsToman(long estimatedSavingsToman) { this.estimatedSavingsToman = estimatedSavingsToman; }
    public String getScenarioCode() { return scenarioCode; }
    public void setScenarioCode(String scenarioCode) { this.scenarioCode = scenarioCode; }
    public String getAllocationsJson() { return allocationsJson; }
    public void setAllocationsJson(String allocationsJson) { this.allocationsJson = allocationsJson; }
    public String getRationaleEn() { return rationaleEn; }
    public void setRationaleEn(String rationaleEn) { this.rationaleEn = rationaleEn; }
    public String getRationaleFa() { return rationaleFa; }
    public void setRationaleFa(String rationaleFa) { this.rationaleFa = rationaleFa; }
    public String getPolicyCitationsJson() { return policyCitationsJson; }
    public void setPolicyCitationsJson(String policyCitationsJson) { this.policyCitationsJson = policyCitationsJson; }
    public long getPolicyEpochAtCreation() { return policyEpochAtCreation; }
    public void setPolicyEpochAtCreation(long policyEpochAtCreation) { this.policyEpochAtCreation = policyEpochAtCreation; }
    public String getAppliedPoliciesJson() { return appliedPoliciesJson; }
    public void setAppliedPoliciesJson(String appliedPoliciesJson) { this.appliedPoliciesJson = appliedPoliciesJson; }
    public boolean isPolicyInvalidated() { return policyInvalidated; }
    public void setPolicyInvalidated(boolean policyInvalidated) { this.policyInvalidated = policyInvalidated; }
    public String getPolicyInvalidationReason() { return policyInvalidationReason; }
    public void setPolicyInvalidationReason(String policyInvalidationReason) { this.policyInvalidationReason = policyInvalidationReason; }
    public int getUnfulfilledShortageCartons() { return unfulfilledShortageCartons; }
    public void setUnfulfilledShortageCartons(int unfulfilledShortageCartons) { this.unfulfilledShortageCartons = unfulfilledShortageCartons; }
    public String getFeasibilityStatus() { return feasibilityStatus; }
    public void setFeasibilityStatus(String feasibilityStatus) { this.feasibilityStatus = feasibilityStatus; }
    public String getCreatedBy() { return createdBy; }
    public void setCreatedBy(String createdBy) { this.createdBy = createdBy; }
    public boolean isCreatedByAi() { return createdByAi; }
    public void setCreatedByAi(boolean createdByAi) { this.createdByAi = createdByAi; }
    public String getApprovedBy() { return approvedBy; }
    public void setApprovedBy(String approvedBy) { this.approvedBy = approvedBy; }
    public Instant getApprovedAt() { return approvedAt; }
    public void setApprovedAt(Instant approvedAt) { this.approvedAt = approvedAt; }
    public Instant getExecutedAt() { return executedAt; }
    public void setExecutedAt(Instant executedAt) { this.executedAt = executedAt; }
    public String getRejectionReason() { return rejectionReason; }
    public void setRejectionReason(String rejectionReason) { this.rejectionReason = rejectionReason; }
    public String getFailureReason() { return failureReason; }
    public void setFailureReason(String failureReason) { this.failureReason = failureReason; }
    public String getIdempotencyKey() { return idempotencyKey; }
    public void setIdempotencyKey(String idempotencyKey) { this.idempotencyKey = idempotencyKey; }
    public Long getVersion() { return version; }
    public void setVersion(Long version) { this.version = version; }
    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(Instant updatedAt) { this.updatedAt = updatedAt; }
}
