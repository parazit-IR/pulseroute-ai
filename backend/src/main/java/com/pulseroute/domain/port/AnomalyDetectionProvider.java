package com.pulseroute.domain.port;

import java.util.List;
import java.util.Map;

public interface AnomalyDetectionProvider {
    record AnomalyFinding(String referenceCode, String warehouseCode, String anomalyType, double score, String severity, String explanationEn, String explanationFa) {}

    List<AnomalyFinding> detectAnomalies(List<Map<String, Object>> records);
    ProviderCapability capability();
}
