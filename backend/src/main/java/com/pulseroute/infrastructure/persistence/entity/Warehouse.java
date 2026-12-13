package com.pulseroute.infrastructure.persistence.entity;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "warehouses")
public class Warehouse {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "code", length = 32, nullable = false, unique = true)
    private String code;

    @Column(name = "name_en", length = 128, nullable = false)
    private String nameEn;

    @Column(name = "name_fa", length = 128, nullable = false)
    private String nameFa;

    @Column(name = "city_en", length = 64, nullable = false)
    private String cityEn;

    @Column(name = "city_fa", length = 64, nullable = false)
    private String cityFa;

    @Column(name = "warehouse_type", length = 32, nullable = false)
    private String warehouseType;

    @Column(name = "latitude", nullable = false)
    private double latitude;

    @Column(name = "longitude", nullable = false)
    private double longitude;

    @Column(name = "capacity_cartons", nullable = false)
    private int capacityCartons;

    @Column(name = "operating_cost_per_carton_toman", nullable = false)
    private long operatingCostPerCartonToman;

    @Column(name = "active", nullable = false)
    private boolean active = true;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt = Instant.now();

    public Warehouse() {
    }

    public Warehouse(String code, String nameEn, String nameFa, String cityEn, String cityFa,
                     String warehouseType, double latitude, double longitude,
                     int capacityCartons, long operatingCostPerCartonToman, Instant updatedAt) {
        this.code = code;
        this.nameEn = nameEn;
        this.nameFa = nameFa;
        this.cityEn = cityEn;
        this.cityFa = cityFa;
        this.warehouseType = warehouseType;
        this.latitude = latitude;
        this.longitude = longitude;
        this.capacityCartons = capacityCartons;
        this.operatingCostPerCartonToman = operatingCostPerCartonToman;
        this.active = true;
        this.updatedAt = updatedAt;
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getCode() { return code; }
    public void setCode(String code) { this.code = code; }
    public String getNameEn() { return nameEn; }
    public void setNameEn(String nameEn) { this.nameEn = nameEn; }
    public String getNameFa() { return nameFa; }
    public void setNameFa(String nameFa) { this.nameFa = nameFa; }
    public String getCityEn() { return cityEn; }
    public void setCityEn(String cityEn) { this.cityEn = cityEn; }
    public String getCityFa() { return cityFa; }
    public void setCityFa(String cityFa) { this.cityFa = cityFa; }
    public String getWarehouseType() { return warehouseType; }
    public void setWarehouseType(String warehouseType) { this.warehouseType = warehouseType; }
    public double getLatitude() { return latitude; }
    public void setLatitude(double latitude) { this.latitude = latitude; }
    public double getLongitude() { return longitude; }
    public void setLongitude(double longitude) { this.longitude = longitude; }
    public int getCapacityCartons() { return capacityCartons; }
    public void setCapacityCartons(int capacityCartons) { this.capacityCartons = capacityCartons; }
    public long getOperatingCostPerCartonToman() { return operatingCostPerCartonToman; }
    public void setOperatingCostPerCartonToman(long operatingCostPerCartonToman) { this.operatingCostPerCartonToman = operatingCostPerCartonToman; }
    public boolean isActive() { return active; }
    public void setActive(boolean active) { this.active = active; }
    public Instant getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(Instant updatedAt) { this.updatedAt = updatedAt; }
}
