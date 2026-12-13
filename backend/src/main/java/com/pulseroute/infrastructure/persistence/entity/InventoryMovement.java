package com.pulseroute.infrastructure.persistence.entity;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "inventory_movements")
public class InventoryMovement {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "movement_code", length = 64, nullable = false, unique = true)
    private String movementCode;

    @Column(name = "warehouse_code", length = 32, nullable = false)
    private String warehouseCode;

    @Column(name = "product_sku", length = 32, nullable = false)
    private String productSku;

    @Column(name = "movement_type", length = 32, nullable = false)
    private String movementType;

    @Column(name = "delta_cartons", nullable = false)
    private int deltaCartons;

    @Column(name = "balance_after_cartons", nullable = false)
    private int balanceAfterCartons;

    @Column(name = "reference_code", length = 64)
    private String referenceCode;

    @Column(name = "occurred_at", nullable = false)
    private Instant occurredAt = Instant.now();

    public InventoryMovement() {
    }

    public InventoryMovement(String movementCode, String warehouseCode, String productSku,
                             String movementType, int deltaCartons, int balanceAfterCartons,
                             String referenceCode, Instant occurredAt) {
        this.movementCode = movementCode;
        this.warehouseCode = warehouseCode;
        this.productSku = productSku;
        this.movementType = movementType;
        this.deltaCartons = deltaCartons;
        this.balanceAfterCartons = balanceAfterCartons;
        this.referenceCode = referenceCode;
        this.occurredAt = occurredAt;
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getMovementCode() { return movementCode; }
    public void setMovementCode(String movementCode) { this.movementCode = movementCode; }
    public String getWarehouseCode() { return warehouseCode; }
    public void setWarehouseCode(String warehouseCode) { this.warehouseCode = warehouseCode; }
    public String getProductSku() { return productSku; }
    public void setProductSku(String productSku) { this.productSku = productSku; }
    public String getMovementType() { return movementType; }
    public void setMovementType(String movementType) { this.movementType = movementType; }
    public int getDeltaCartons() { return deltaCartons; }
    public void setDeltaCartons(int deltaCartons) { this.deltaCartons = deltaCartons; }
    public int getBalanceAfterCartons() { return balanceAfterCartons; }
    public void setBalanceAfterCartons(int balanceAfterCartons) { this.balanceAfterCartons = balanceAfterCartons; }
    public String getReferenceCode() { return referenceCode; }
    public void setReferenceCode(String referenceCode) { this.referenceCode = referenceCode; }
    public Instant getOccurredAt() { return occurredAt; }
    public void setOccurredAt(Instant occurredAt) { this.occurredAt = occurredAt; }
}
