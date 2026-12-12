package com.pulseroute.domain.port;

import java.util.List;

public interface TransportDataProvider {
    record ShipmentSnapshot(String shipmentCode, String sourceWarehouseCode, String destinationWarehouseCode,
                            String productSku, int quantityCartons, String vehicleCode, double distanceKm,
                            double plannedTransitHours, double actualTransitHours, long transportCostToman,
                            String status, boolean anomalyFlagged) {}

    List<ShipmentSnapshot> loadShipments(int seed, String profile);
    ProviderCapability capability();
}
