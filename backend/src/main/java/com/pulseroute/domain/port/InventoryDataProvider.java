package com.pulseroute.domain.port;

import java.util.List;

public interface InventoryDataProvider {
    record InventorySnapshot(String warehouseCode, String productSku, int onHandCartons, int reservedCartons,
                             int inboundCartons, int safetyStockCartons, int reorderPointCartons, double leadTimeDays) {}

    List<InventorySnapshot> loadInventory(int seed, String profile);
    List<InventorySnapshot> parseCsv(String csvContent);
    ProviderCapability capability();
}
