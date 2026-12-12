package com.pulseroute.domain.port;

import java.util.List;
import java.util.Map;

public interface ForecastProvider {
    record ForecastItem(String warehouseCode, String productSku, int horizonDays, String horizonLabel,
                        int predictedDemandCartons, int lowerBoundCartons, int upperBoundCartons,
                        double stockoutRiskScore, String stockoutRiskLevel, int projectedShortageCartons,
                        String modelVersion) {}

    List<ForecastItem> predictDemand(List<String> warehouseCodes, List<String> productSkus, List<Integer> horizonsDays, double demandMultiplier);
    Map<String, Object> trainAndEvaluate(int seed);
    ProviderCapability capability();
}
