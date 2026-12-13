package com.pulseroute.infrastructure.persistence.entity;

import jakarta.persistence.*;
import java.time.Instant;
import java.time.LocalDate;

@Entity
@Table(
        name = "inventory_items",
        uniqueConstraints = @UniqueConstraint(columnNames = {"warehouse_code", "product_sku"})
)
public class InventoryItem {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "warehouse_code", length = 32, nullable = false)
    private String warehouseCode;

    @Column(name = "product_sku", length = 32, nullable = false)
    private String productSku;

    @Column(name = "on_hand_cartons", nullable = false)
    private int onHandCartons;

    @Column(name = "reserved_cartons", nullable = false)
    private int reservedCartons = 0;

    @Column(name = "inbound_cartons", nullable = false)
    private int inboundCartons = 0;

    @Column(name = "safety_stock_cartons", nullable = false)
    private int safetyStockCartons = 0;

    @Column(name = "reorder_point_cartons", nullable = false)
    private int reorderPointCartons = 0;

    @Column(name = "replenishment_lead_time_days", nullable = false)
    private double replenishmentLeadTimeDays = 2.0;

    @Column(name = "nearest_expiry_date")
    private LocalDate nearestExpiryDate;

    @Version
    @Column(name = "version", nullable = false)
    private Long version = 0L;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt = Instant.now();

    public InventoryItem() {
    }

    public InventoryItem(String warehouseCode, String productSku, int onHandCartons, int reservedCartons,
                         int inboundCartons, int safetyStockCartons, int reorderPointCartons,
                         double replenishmentLeadTimeDays, LocalDate nearestExpiryDate, Instant updatedAt) {
        this.warehouseCode = warehouseCode;
        this.productSku = productSku;
        this.onHandCartons = onHandCartons;
        this.reservedCartons = reservedCartons;
        this.inboundCartons = inboundCartons;
        this.safetyStockCartons = safetyStockCartons;
        this.reorderPointCartons = reorderPointCartons;
        this.replenishmentLeadTimeDays = replenishmentLeadTimeDays;
        this.nearestExpiryDate = nearestExpiryDate;
        this.updatedAt = updatedAt;
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getWarehouseCode() { return warehouseCode; }
    public void setWarehouseCode(String warehouseCode) { this.warehouseCode = warehouseCode; }
    public String getProductSku() { return productSku; }
    public void setProductSku(String productSku) { this.productSku = productSku; }
    public int getOnHandCartons() { return onHandCartons; }
    public void setOnHandCartons(int onHandCartons) { this.onHandCartons = onHandCartons; }
    public int getReservedCartons() { return reservedCartons; }
    public void setReservedCartons(int reservedCartons) { this.reservedCartons = reservedCartons; }
    public int getInboundCartons() { return inboundCartons; }
    public void setInboundCartons(int inboundCartons) { this.inboundCartons = inboundCartons; }
    public int getSafetyStockCartons() { return safetyStockCartons; }
    public void setSafetyStockCartons(int safetyStockCartons) { this.safetyStockCartons = safetyStockCartons; }
    public int getReorderPointCartons() { return reorderPointCartons; }
    public void setReorderPointCartons(int reorderPointCartons) { this.reorderPointCartons = reorderPointCartons; }
    public double getReplenishmentLeadTimeDays() { return replenishmentLeadTimeDays; }
    public void setReplenishmentLeadTimeDays(double replenishmentLeadTimeDays) { this.replenishmentLeadTimeDays = replenishmentLeadTimeDays; }
    public LocalDate getNearestExpiryDate() { return nearestExpiryDate; }
    public void setNearestExpiryDate(LocalDate nearestExpiryDate) { this.nearestExpiryDate = nearestExpiryDate; }
    public Long getVersion() { return version; }
    public void setVersion(Long version) { this.version = version; }
    public Instant getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(Instant updatedAt) { this.updatedAt = updatedAt; }
}
