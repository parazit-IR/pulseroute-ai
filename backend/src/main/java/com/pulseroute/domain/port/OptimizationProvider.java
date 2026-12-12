package com.pulseroute.domain.port;

import java.util.List;
import java.util.Map;

public interface OptimizationProvider {
    record SourceStock(String warehouseCode, int onHandCartons, int reservedCartons, int safetyStockCartons,
                       long costPerCartonToman, long fixedVehicleCostToman, int vehicleCapacityCartons,
                       int availableVehicles, double distanceKm, double transitHours) {}
    record RedistributionRequest(String destinationWarehouseCode, String productSku, int requiredShortageCartons,
                                 int destinationFreeCapacityCartons, double maxDeliveryHours, double timeLimitSeconds,
                                 List<SourceStock> sources) {}
    record TransferAllocation(String sourceWarehouseCode, String destinationWarehouseCode, String productSku,
                              int quantityCartons, int vehiclesUsed, long costToman, double transitHours) {}
    record ScenarioResult(String scenarioCode, String scenarioName, String objectiveFocus,
                          String solverStatus, boolean provenOptimal, double solveDurationMs,
                          int fulfilledCartons, int unfulfilledCartons, long totalCostToman,
                          long baselineCostToman, long costDifferenceToman, int requiredVehicles,
                          double estimatedDeliveryHours, List<TransferAllocation> allocations,
                          List<String> constraintViolations) {}

    List<ScenarioResult> solveRedistribution(RedistributionRequest request);
    Map<String, Object> solveVehicleRoutes(Map<String, Object> routingRequest);
    ProviderCapability capability();
}
