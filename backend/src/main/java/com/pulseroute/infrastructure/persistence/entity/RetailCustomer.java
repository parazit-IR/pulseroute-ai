package com.pulseroute.infrastructure.persistence.entity;

import jakarta.persistence.*;

@Entity
@Table(name = "retail_customers")
public class RetailCustomer {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "customer_code", length = 32, nullable = false, unique = true)
    private String customerCode;

    @Column(name = "name_en", length = 160, nullable = false)
    private String nameEn;

    @Column(name = "name_fa", length = 160, nullable = false)
    private String nameFa;

    @Column(name = "city_en", length = 64, nullable = false)
    private String cityEn;

    @Column(name = "assigned_warehouse_code", length = 32, nullable = false)
    private String assignedWarehouseCode;

    @Column(name = "tier", length = 24, nullable = false)
    private String tier;

    @Column(name = "latitude", nullable = false)
    private double latitude;

    @Column(name = "longitude", nullable = false)
    private double longitude;

    public RetailCustomer() {
    }

    public RetailCustomer(String customerCode, String nameEn, String nameFa, String cityEn,
                          String assignedWarehouseCode, String tier, double latitude, double longitude) {
        this.customerCode = customerCode;
        this.nameEn = nameEn;
        this.nameFa = nameFa;
        this.cityEn = cityEn;
        this.assignedWarehouseCode = assignedWarehouseCode;
        this.tier = tier;
        this.latitude = latitude;
        this.longitude = longitude;
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getCustomerCode() { return customerCode; }
    public void setCustomerCode(String customerCode) { this.customerCode = customerCode; }
    public String getNameEn() { return nameEn; }
    public void setNameEn(String nameEn) { this.nameEn = nameEn; }
    public String getNameFa() { return nameFa; }
    public void setNameFa(String nameFa) { this.nameFa = nameFa; }
    public String getCityEn() { return cityEn; }
    public void setCityEn(String cityEn) { this.cityEn = cityEn; }
    public String getAssignedWarehouseCode() { return assignedWarehouseCode; }
    public void setAssignedWarehouseCode(String assignedWarehouseCode) { this.assignedWarehouseCode = assignedWarehouseCode; }
    public String getTier() { return tier; }
    public void setTier(String tier) { this.tier = tier; }
    public double getLatitude() { return latitude; }
    public void setLatitude(double latitude) { this.latitude = latitude; }
    public double getLongitude() { return longitude; }
    public void setLongitude(double longitude) { this.longitude = longitude; }
}
