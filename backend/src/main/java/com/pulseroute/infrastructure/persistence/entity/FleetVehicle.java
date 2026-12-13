package com.pulseroute.infrastructure.persistence.entity;

import jakarta.persistence.*;

@Entity
@Table(name = "fleet_vehicles")
public class FleetVehicle {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "vehicle_code", length = 32, nullable = false, unique = true)
    private String vehicleCode;

    @Column(name = "plate_number", length = 32, nullable = false)
    private String plateNumber;

    @Column(name = "vehicle_type", length = 32, nullable = false)
    private String vehicleType;

    @Column(name = "home_warehouse_code", length = 32, nullable = false)
    private String homeWarehouseCode;

    @Column(name = "current_warehouse_code", length = 32, nullable = false)
    private String currentWarehouseCode;

    @Column(name = "capacity_cartons", nullable = false)
    private int capacityCartons;

    @Column(name = "cold_chain_capable", nullable = false)
    private boolean coldChainCapable = false;

    @Column(name = "fixed_dispatch_cost_toman", nullable = false)
    private long fixedDispatchCostToman;

    @Column(name = "cost_per_km_toman", nullable = false)
    private long costPerKmToman;

    @Column(name = "status", length = 24, nullable = false)
    private String status;

    @Column(name = "utilization_pct", nullable = false)
    private double utilizationPct = 0.0;

    public FleetVehicle() {
    }

    public FleetVehicle(String vehicleCode, String plateNumber, String vehicleType,
                        String homeWarehouseCode, String currentWarehouseCode,
                        int capacityCartons, boolean coldChainCapable,
                        long fixedDispatchCostToman, long costPerKmToman,
                        String status, double utilizationPct) {
        this.vehicleCode = vehicleCode;
        this.plateNumber = plateNumber;
        this.vehicleType = vehicleType;
        this.homeWarehouseCode = homeWarehouseCode;
        this.currentWarehouseCode = currentWarehouseCode;
        this.capacityCartons = capacityCartons;
        this.coldChainCapable = coldChainCapable;
        this.fixedDispatchCostToman = fixedDispatchCostToman;
        this.costPerKmToman = costPerKmToman;
        this.status = status;
        this.utilizationPct = utilizationPct;
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getVehicleCode() { return vehicleCode; }
    public void setVehicleCode(String vehicleCode) { this.vehicleCode = vehicleCode; }
    public String getPlateNumber() { return plateNumber; }
    public void setPlateNumber(String plateNumber) { this.plateNumber = plateNumber; }
    public String getVehicleType() { return vehicleType; }
    public void setVehicleType(String vehicleType) { this.vehicleType = vehicleType; }
    public String getHomeWarehouseCode() { return homeWarehouseCode; }
    public void setHomeWarehouseCode(String homeWarehouseCode) { this.homeWarehouseCode = homeWarehouseCode; }
    public String getCurrentWarehouseCode() { return currentWarehouseCode; }
    public void setCurrentWarehouseCode(String currentWarehouseCode) { this.currentWarehouseCode = currentWarehouseCode; }
    public int getCapacityCartons() { return capacityCartons; }
    public void setCapacityCartons(int capacityCartons) { this.capacityCartons = capacityCartons; }
    public boolean isColdChainCapable() { return coldChainCapable; }
    public void setColdChainCapable(boolean coldChainCapable) { this.coldChainCapable = coldChainCapable; }
    public long getFixedDispatchCostToman() { return fixedDispatchCostToman; }
    public void setFixedDispatchCostToman(long fixedDispatchCostToman) { this.fixedDispatchCostToman = fixedDispatchCostToman; }
    public long getCostPerKmToman() { return costPerKmToman; }
    public void setCostPerKmToman(long costPerKmToman) { this.costPerKmToman = costPerKmToman; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public double getUtilizationPct() { return utilizationPct; }
    public void setUtilizationPct(double utilizationPct) { this.utilizationPct = utilizationPct; }
}
