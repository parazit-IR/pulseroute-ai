package com.pulseroute.domain.port;

import java.time.LocalDate;
import java.util.List;

public interface SalesDataProvider {
    record SalesSnapshot(String orderNumber, String customerCode, String warehouseCode, String productSku,
                         int orderedCartons, int fulfilledCartons, int stockoutShortfallCartons,
                         long totalAmountToman, boolean promoApplied, LocalDate orderDate) {}

    List<SalesSnapshot> loadHistoricalSales(int seed, String profile);
    ProviderCapability capability();
}
