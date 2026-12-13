package com.pulseroute.infrastructure.persistence.entity;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "shipments")
public class Shipment {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "shipment_code", length = 64, nullable = false, unique = true)
    private String shipmentCode;

    @Column(name = "shipment_type", length = 32, nullable = false)
    private String shipmentType;

    @Column(name = "source_warehouse_code", length = 32, nullable = false)
    private String sourceWarehouseCode;

    @Column(name = "destination_warehouse_code", length = 32)
    private String destinationWarehouseCode;

    @Column(name = "product_sku", length = 32, nullable = false)
    private String productSku;

    @Column(name = "quantity_cartons", nullable = false)
    private int quantityCartons;

    @Column(name = "vehicle_code", length = 32)
    private String vehicleCode;

    @Column(name = "distance_km", nullable = false)
    private double distanceKm;

    @Column(name = "planned_transit_hours", nullable = false)
    private double plannedTransitHours;

    @Column(name = "actual_transit_hours")
    private Double actualTransitHours;

    @Column(name = "delay_hours", nullable = false)
    private double delayHours = 0.0;

    @Column(name = "transport_cost_toman", nullable = false)
    private long transportCostToman;

    @Column(name = "cost_per_carton_toman", nullable = false)
    private long costPerCartonToman;

    @Column(name = "status", length = 24, nullable = false)
    private String status;

    @Column(name = "anomaly_flagged", nullable = false)
    private boolean anomalyFlagged = false;

    @Column(name = "dispatched_at", nullable = false)
    private Instant dispatchedAt = Instant.now();

    @Column(name = "delivered_at")
    private Instant deliveredAt;

    public Shipment() {
    }

    public Shipment(String shipmentCode, String shipmentType, String sourceWarehouseCode,
                    String destinationWarehouseCode, String productSku, int quantityCartons,
                    String vehicleCode, double distanceKm, double plannedTransitHours,
                    Double actualTransitHours, double delayHours, long transportCostToman,
                    long costPerCartonToman, String status, boolean anomalyFlagged,
                    Instant dispatchedAt, Instant deliveredAt) {
        this.shipmentCode = shipmentCode;
        this.shipmentType = shipmentType;
        this.sourceWarehouseCode = sourceWarehouseCode;
        this.destinationWarehouseCode = destinationWarehouseCode;
        this.productSku = productSku;
        this.quantityCartons = quantityCartons;
        this.vehicleCode = vehicleCode;
        this.distanceKm = distanceKm;
        this.plannedTransitHours = plannedTransitHours;
        this.actualTransitHours = actualTransitHours;
        this.delayHours = delayHours;
        this.transportCostToman = transportCostToman;
        this.costPerCartonToman = costPerCartonToman;
        this.status = status;
        this.anomalyFlagged = anomalyFlagged;
        this.dispatchedAt = dispatchedAt;
        this.deliveredAt = deliveredAt;
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getShipmentCode() { return shipmentCode; }
    public void setShipmentCode(String shipmentCode) { this.shipmentCode = shipmentCode; }
    public String getShipmentType() { return shipmentType; }
    public void setShipmentType(String shipmentType) { this.shipmentType = shipmentType; }
    public String getSourceWarehouseCode() { return sourceWarehouseCode; }
    public void setSourceWarehouseCode(String sourceWarehouseCode) { this.sourceWarehouseCode = sourceWarehouseCode; }
    public String getDestinationWarehouseCode() { return destinationWarehouseCode; }
    public void setDestinationWarehouseCode(String destinationWarehouseCode) { this.destinationWarehouseCode = destinationWarehouseCode; }
    public String getProductSku() { return productSku; }
    public void setProductSku(String productSku) { this.productSku = productSku; }
    public int getQuantityCartons() { return quantityCartons; }
    public void setQuantityCartons(int quantityCartons) { this.quantityCartons = quantityCartons; }
    public String getVehicleCode() { return vehicleCode; }
    public void setVehicleCode(String vehicleCode) { this.vehicleCode = vehicleCode; }
    public double getDistanceKm() { return distanceKm; }
    public void setDistanceKm(double distanceKm) { this.distanceKm = distanceKm; }
    public double getPlannedTransitHours() { return plannedTransitHours; }
    public void setPlannedTransitHours(double plannedTransitHours) { this.plannedTransitHours = plannedTransitHours; }
    public Double getActualTransitHours() { return actualTransitHours; }
    public void setActualTransitHours(Double actualTransitHours) { this.actualTransitHours = actualTransitHours; }
    public double getDelayHours() { return delayHours; }
    public void setDelayHours(double delayHours) { this.delayHours = delayHours; }
    public long getTransportCostToman() { return transportCostToman; }
    public void setTransportCostToman(long transportCostToman) { this.transportCostToman = transportCostToman; }
    public long getCostPerCartonToman() { return costPerCartonToman; }
    public void setCostPerCartonToman(long costPerCartonToman) { this.costPerCartonToman = costPerCartonToman; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public boolean isAnomalyFlagged() { return anomalyFlagged; }
    public void setAnomalyFlagged(boolean anomalyFlagged) { this.anomalyFlagged = anomalyFlagged; }
    public Instant getDispatchedAt() { return dispatchedAt; }
    public void setDispatchedAt(Instant dispatchedAt) { this.dispatchedAt = dispatchedAt; }
    public Instant getDeliveredAt() { return deliveredAt; }
    public void setDeliveredAt(Instant deliveredAt) { this.deliveredAt = deliveredAt; }
}
