package com.pulseroute.infrastructure.persistence.entity;

import jakarta.persistence.*;

@Entity
@Table(name = "products")
public class Product {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "sku", length = 32, nullable = false, unique = true)
    private String sku;

    @Column(name = "name_en", length = 160, nullable = false)
    private String nameEn;

    @Column(name = "name_fa", length = 160, nullable = false)
    private String nameFa;

    @Column(name = "category_code", length = 32, nullable = false)
    private String categoryCode;

    @Column(name = "unit_price_toman", nullable = false)
    private long unitPriceToman;

    @Column(name = "unit_cost_toman", nullable = false)
    private long unitCostToman;

    @Column(name = "units_per_carton", nullable = false)
    private int unitsPerCarton = 12;

    @Column(name = "weight_kg_per_carton", nullable = false)
    private double weightKgPerCarton = 6.0;

    @Column(name = "promo_active", nullable = false)
    private boolean promoActive = false;

    @Column(name = "promo_discount_pct", nullable = false)
    private double promoDiscountPct = 0.0;

    @Column(name = "active", nullable = false)
    private boolean active = true;

    public Product() {
    }

    public Product(String sku, String nameEn, String nameFa, String categoryCode,
                   long unitPriceToman, long unitCostToman, int unitsPerCarton,
                   double weightKgPerCarton, boolean promoActive, double promoDiscountPct) {
        this.sku = sku;
        this.nameEn = nameEn;
        this.nameFa = nameFa;
        this.categoryCode = categoryCode;
        this.unitPriceToman = unitPriceToman;
        this.unitCostToman = unitCostToman;
        this.unitsPerCarton = unitsPerCarton;
        this.weightKgPerCarton = weightKgPerCarton;
        this.promoActive = promoActive;
        this.promoDiscountPct = promoDiscountPct;
        this.active = true;
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getSku() { return sku; }
    public void setSku(String sku) { this.sku = sku; }
    public String getNameEn() { return nameEn; }
    public void setNameEn(String nameEn) { this.nameEn = nameEn; }
    public String getNameFa() { return nameFa; }
    public void setNameFa(String nameFa) { this.nameFa = nameFa; }
    public String getCategoryCode() { return categoryCode; }
    public void setCategoryCode(String categoryCode) { this.categoryCode = categoryCode; }
    public long getUnitPriceToman() { return unitPriceToman; }
    public void setUnitPriceToman(long unitPriceToman) { this.unitPriceToman = unitPriceToman; }
    public long getUnitCostToman() { return unitCostToman; }
    public void setUnitCostToman(long unitCostToman) { this.unitCostToman = unitCostToman; }
    public int getUnitsPerCarton() { return unitsPerCarton; }
    public void setUnitsPerCarton(int unitsPerCarton) { this.unitsPerCarton = unitsPerCarton; }
    public double getWeightKgPerCarton() { return weightKgPerCarton; }
    public void setWeightKgPerCarton(double weightKgPerCarton) { this.weightKgPerCarton = weightKgPerCarton; }
    public boolean isPromoActive() { return promoActive; }
    public void setPromoActive(boolean promoActive) { this.promoActive = promoActive; }
    public double getPromoDiscountPct() { return promoDiscountPct; }
    public void setPromoDiscountPct(double promoDiscountPct) { this.promoDiscountPct = promoDiscountPct; }
    public boolean isActive() { return active; }
    public void setActive(boolean active) { this.active = active; }
}
