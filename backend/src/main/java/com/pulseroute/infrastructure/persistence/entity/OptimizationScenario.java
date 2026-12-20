package com.pulseroute.infrastructure.persistence.entity;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "optimization_scenarios")
public class OptimizationScenario {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "scenario_code", length = 64, nullable = false, unique = true)
    private String scenarioCode;

    @Column(name = "scenario_name", length = 160, nullable = false)
    private String scenarioName;

    @Column(name = "objective_focus", length = 32, nullable = false)
    private String objectiveFocus;

    @Column(name = "destination_warehouse_code", length = 32, nullable = false)
    private String destinationWarehouseCode;

    @Column(name = "product_sku", length = 32, nullable = false)
    private String productSku;

    @Column(name = "required_shortage_cartons", nullable = false)
    private int requiredShortageCartons;

    @Column(name = "fulfilled_cartons", nullable = false)
    private int fulfilledCartons;

    @Column(name = "unfulfilled_cartons", nullable = false)
    private int unfulfilledCartons;

    @Column(name = "total_cost_toman", nullable = false)
    private long totalCostToman;

    @Column(name = "baseline_cost_toman", nullable = false)
    private long baselineCostToman;

    @Column(name = "cost_savings_toman", nullable = false)
    private long costSavingsToman;

    @Column(name = "required_vehicles", nullable = false)
    private int requiredVehicles;

    @Column(name = "estimated_delivery_hours", nullable = false)
    private double estimatedDeliveryHours;

    @Column(name = "solver_provider", length = 32, nullable = false)
    private String solverProvider;

    @Column(name = "solver_status", length = 24, nullable = false)
    private String solverStatus;

    @Column(name = "proven_optimal", nullable = false)
    private boolean provenOptimal = false;

    @Column(name = "solve_duration_ms", nullable = false)
    private double solveDurationMs;

    @Column(name = "allocations_json", columnDefinition = "TEXT", nullable = false)
    private String allocationsJson;

    @Column(name = "blocked_warehouses_json", columnDefinition = "TEXT", nullable = false)
    private String blockedWarehousesJson = "[]";

    @Column(name = "applied_policies_json", columnDefinition = "TEXT", nullable = false)
    private String appliedPoliciesJson = "[]";

    @Column(name = "feasibility_status", length = 32, nullable = false)
    private String feasibilityStatus = "FEASIBLE";

    @Column(name = "explanation_en", columnDefinition = "TEXT")
    private String explanationEn;

    @Column(name = "explanation_fa", columnDefinition = "TEXT")
    private String explanationFa;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt = Instant.now();

    public OptimizationScenario() {
    }

    public OptimizationScenario(String scenarioCode, String scenarioName, String objectiveFocus,
                                String destinationWarehouseCode, String productSku,
                                int requiredShortageCartons, int fulfilledCartons, int unfulfilledCartons,
                                long totalCostToman, long baselineCostToman, long costSavingsToman,
                                int requiredVehicles, double estimatedDeliveryHours,
                                String solverProvider, String solverStatus, boolean provenOptimal,
                                double solveDurationMs, String allocationsJson, Instant createdAt) {
        this.scenarioCode = scenarioCode;
        this.scenarioName = scenarioName;
        this.objectiveFocus = objectiveFocus;
        this.destinationWarehouseCode = destinationWarehouseCode;
        this.productSku = productSku;
        this.requiredShortageCartons = requiredShortageCartons;
        this.fulfilledCartons = fulfilledCartons;
        this.unfulfilledCartons = unfulfilledCartons;
        this.totalCostToman = totalCostToman;
        this.baselineCostToman = baselineCostToman;
        this.costSavingsToman = costSavingsToman;
        this.requiredVehicles = requiredVehicles;
        this.estimatedDeliveryHours = estimatedDeliveryHours;
        this.solverProvider = solverProvider;
        this.solverStatus = solverStatus;
        this.provenOptimal = provenOptimal;
        this.solveDurationMs = solveDurationMs;
        this.allocationsJson = allocationsJson;
        this.createdAt = createdAt;
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getScenarioCode() { return scenarioCode; }
    public void setScenarioCode(String scenarioCode) { this.scenarioCode = scenarioCode; }
    public String getScenarioName() { return scenarioName; }
    public void setScenarioName(String scenarioName) { this.scenarioName = scenarioName; }
    public String getObjectiveFocus() { return objectiveFocus; }
    public void setObjectiveFocus(String objectiveFocus) { this.objectiveFocus = objectiveFocus; }
    public String getDestinationWarehouseCode() { return destinationWarehouseCode; }
    public void setDestinationWarehouseCode(String destinationWarehouseCode) { this.destinationWarehouseCode = destinationWarehouseCode; }
    public String getProductSku() { return productSku; }
    public void setProductSku(String productSku) { this.productSku = productSku; }
    public int getRequiredShortageCartons() { return requiredShortageCartons; }
    public void setRequiredShortageCartons(int requiredShortageCartons) { this.requiredShortageCartons = requiredShortageCartons; }
    public int getFulfilledCartons() { return fulfilledCartons; }
    public void setFulfilledCartons(int fulfilledCartons) { this.fulfilledCartons = fulfilledCartons; }
    public int getUnfulfilledCartons() { return unfulfilledCartons; }
    public void setUnfulfilledCartons(int unfulfilledCartons) { this.unfulfilledCartons = unfulfilledCartons; }
    public long getTotalCostToman() { return totalCostToman; }
    public void setTotalCostToman(long totalCostToman) { this.totalCostToman = totalCostToman; }
    public long getBaselineCostToman() { return baselineCostToman; }
    public void setBaselineCostToman(long baselineCostToman) { this.baselineCostToman = baselineCostToman; }
    public long getCostSavingsToman() { return costSavingsToman; }
    public void setCostSavingsToman(long costSavingsToman) { this.costSavingsToman = costSavingsToman; }
    public int getRequiredVehicles() { return requiredVehicles; }
    public void setRequiredVehicles(int requiredVehicles) { this.requiredVehicles = requiredVehicles; }
    public double getEstimatedDeliveryHours() { return estimatedDeliveryHours; }
    public void setEstimatedDeliveryHours(double estimatedDeliveryHours) { this.estimatedDeliveryHours = estimatedDeliveryHours; }
    public String getSolverProvider() { return solverProvider; }
    public void setSolverProvider(String solverProvider) { this.solverProvider = solverProvider; }
    public String getSolverStatus() { return solverStatus; }
    public void setSolverStatus(String solverStatus) { this.solverStatus = solverStatus; }
    public boolean isProvenOptimal() { return provenOptimal; }
    public void setProvenOptimal(boolean provenOptimal) { this.provenOptimal = provenOptimal; }
    public double getSolveDurationMs() { return solveDurationMs; }
    public void setSolveDurationMs(double solveDurationMs) { this.solveDurationMs = solveDurationMs; }
    public String getAllocationsJson() { return allocationsJson; }
    public void setAllocationsJson(String allocationsJson) { this.allocationsJson = allocationsJson; }
    public String getBlockedWarehousesJson() { return blockedWarehousesJson; }
    public void setBlockedWarehousesJson(String blockedWarehousesJson) { this.blockedWarehousesJson = blockedWarehousesJson; }
    public String getAppliedPoliciesJson() { return appliedPoliciesJson; }
    public void setAppliedPoliciesJson(String appliedPoliciesJson) { this.appliedPoliciesJson = appliedPoliciesJson; }
    public String getFeasibilityStatus() { return feasibilityStatus; }
    public void setFeasibilityStatus(String feasibilityStatus) { this.feasibilityStatus = feasibilityStatus; }
    public String getExplanationEn() { return explanationEn; }
    public void setExplanationEn(String explanationEn) { this.explanationEn = explanationEn; }
    public String getExplanationFa() { return explanationFa; }
    public void setExplanationFa(String explanationFa) { this.explanationFa = explanationFa; }
    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
}
