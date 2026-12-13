package com.pulseroute.infrastructure.persistence.entity;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "inventory_reservations")
public class InventoryReservation {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "reservation_code", length = 64, nullable = false, unique = true)
    private String reservationCode;

    @Column(name = "recommendation_id")
    private Long recommendationId;

    @Column(name = "warehouse_code", length = 32, nullable = false)
    private String warehouseCode;

    @Column(name = "product_sku", length = 32, nullable = false)
    private String productSku;

    @Column(name = "reserved_cartons", nullable = false)
    private int reservedCartons;

    @Column(name = "status", length = 24, nullable = false)
    private String status;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt = Instant.now();

    @Column(name = "resolved_at")
    private Instant resolvedAt;

    public InventoryReservation() {
    }

    public InventoryReservation(String reservationCode, Long recommendationId, String warehouseCode,
                                String productSku, int reservedCartons, String status, Instant createdAt) {
        this.reservationCode = reservationCode;
        this.recommendationId = recommendationId;
        this.warehouseCode = warehouseCode;
        this.productSku = productSku;
        this.reservedCartons = reservedCartons;
        this.status = status;
        this.createdAt = createdAt;
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getReservationCode() { return reservationCode; }
    public void setReservationCode(String reservationCode) { this.reservationCode = reservationCode; }
    public Long getRecommendationId() { return recommendationId; }
    public void setRecommendationId(Long recommendationId) { this.recommendationId = recommendationId; }
    public String getWarehouseCode() { return warehouseCode; }
    public void setWarehouseCode(String warehouseCode) { this.warehouseCode = warehouseCode; }
    public String getProductSku() { return productSku; }
    public void setProductSku(String productSku) { this.productSku = productSku; }
    public int getReservedCartons() { return reservedCartons; }
    public void setReservedCartons(int reservedCartons) { this.reservedCartons = reservedCartons; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
    public Instant getResolvedAt() { return resolvedAt; }
    public void setResolvedAt(Instant resolvedAt) { this.resolvedAt = resolvedAt; }
}
