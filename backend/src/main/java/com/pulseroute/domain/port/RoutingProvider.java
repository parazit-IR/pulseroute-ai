package com.pulseroute.domain.port;

public interface RoutingProvider {
    record CorridorEstimate(String originCode, String destinationCode, double distanceKm,
                            double transitHours, long costPerCartonToman, long fixedTruckCostToman) {}

    CorridorEstimate estimateCorridor(String originCode, String destinationCode);
    ProviderCapability capability();
}
