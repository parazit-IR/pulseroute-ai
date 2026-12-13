package com.pulseroute.infrastructure.persistence.entity;

import jakarta.persistence.*;
import java.time.Instant;
import java.time.LocalDate;

@Entity
@Table(name = "customer_orders")
public class CustomerOrder {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "order_number", length = 64, nullable = false, unique = true)
    private String orderNumber;

    @Column(name = "customer_code", length = 32, nullable = false)
    private String customerCode;

    @Column(name = "warehouse_code", length = 32, nullable = false)
    private String warehouseCode;

    @Column(name = "product_sku", length = 32, nullable = false)
    private String productSku;

    @Column(name = "ordered_cartons", nullable = false)
    private int orderedCartons;

    @Column(name = "fulfilled_cartons", nullable = false)
    private int fulfilledCartons;

    @Column(name = "stockout_shortfall_cartons", nullable = false)
    private int stockoutShortfallCartons = 0;

    @Column(name = "total_amount_toman", nullable = false)
    private long totalAmountToman;

    @Column(name = "status", length = 24, nullable = false)
    private String status;

    @Column(name = "promo_applied", nullable = false)
    private boolean promoApplied = false;

    @Column(name = "order_date", nullable = false)
    private LocalDate orderDate;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt = Instant.now();

    public CustomerOrder() {
    }

    public CustomerOrder(String orderNumber, String customerCode, String warehouseCode, String productSku,
                         int orderedCartons, int fulfilledCartons, int stockoutShortfallCartons,
                         long totalAmountToman, String status, boolean promoApplied,
                         LocalDate orderDate, Instant createdAt) {
        this.orderNumber = orderNumber;
        this.customerCode = customerCode;
        this.warehouseCode = warehouseCode;
        this.productSku = productSku;
        this.orderedCartons = orderedCartons;
        this.fulfilledCartons = fulfilledCartons;
        this.stockoutShortfallCartons = stockoutShortfallCartons;
        this.totalAmountToman = totalAmountToman;
        this.status = status;
        this.promoApplied = promoApplied;
        this.orderDate = orderDate;
        this.createdAt = createdAt;
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getOrderNumber() { return orderNumber; }
    public void setOrderNumber(String orderNumber) { this.orderNumber = orderNumber; }
    public String getCustomerCode() { return customerCode; }
    public void setCustomerCode(String customerCode) { this.customerCode = customerCode; }
    public String getWarehouseCode() { return warehouseCode; }
    public void setWarehouseCode(String warehouseCode) { this.warehouseCode = warehouseCode; }
    public String getProductSku() { return productSku; }
    public void setProductSku(String productSku) { this.productSku = productSku; }
    public int getOrderedCartons() { return orderedCartons; }
    public void setOrderedCartons(int orderedCartons) { this.orderedCartons = orderedCartons; }
    public int getFulfilledCartons() { return fulfilledCartons; }
    public void setFulfilledCartons(int fulfilledCartons) { this.fulfilledCartons = fulfilledCartons; }
    public int getStockoutShortfallCartons() { return stockoutShortfallCartons; }
    public void setStockoutShortfallCartons(int stockoutShortfallCartons) { this.stockoutShortfallCartons = stockoutShortfallCartons; }
    public long getTotalAmountToman() { return totalAmountToman; }
    public void setTotalAmountToman(long totalAmountToman) { this.totalAmountToman = totalAmountToman; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public boolean isPromoApplied() { return promoApplied; }
    public void setPromoApplied(boolean promoApplied) { this.promoApplied = promoApplied; }
    public LocalDate getOrderDate() { return orderDate; }
    public void setOrderDate(LocalDate orderDate) { this.orderDate = orderDate; }
    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
}
