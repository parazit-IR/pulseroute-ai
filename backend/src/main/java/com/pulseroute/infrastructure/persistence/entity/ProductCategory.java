package com.pulseroute.infrastructure.persistence.entity;

import jakarta.persistence.*;

@Entity
@Table(name = "product_categories")
public class ProductCategory {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "code", length = 32, nullable = false, unique = true)
    private String code;

    @Column(name = "name_en", length = 128, nullable = false)
    private String nameEn;

    @Column(name = "name_fa", length = 128, nullable = false)
    private String nameFa;

    @Column(name = "perishable", nullable = false)
    private boolean perishable = false;

    @Column(name = "shelf_life_days", nullable = false)
    private int shelfLifeDays = 365;

    @Column(name = "cold_chain_required", nullable = false)
    private boolean coldChainRequired = false;

    public ProductCategory() {
    }

    public ProductCategory(String code, String nameEn, String nameFa, boolean perishable, int shelfLifeDays, boolean coldChainRequired) {
        this.code = code;
        this.nameEn = nameEn;
        this.nameFa = nameFa;
        this.perishable = perishable;
        this.shelfLifeDays = shelfLifeDays;
        this.coldChainRequired = coldChainRequired;
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getCode() { return code; }
    public void setCode(String code) { this.code = code; }
    public String getNameEn() { return nameEn; }
    public void setNameEn(String nameEn) { this.nameEn = nameEn; }
    public String getNameFa() { return nameFa; }
    public void setNameFa(String nameFa) { this.nameFa = nameFa; }
    public boolean isPerishable() { return perishable; }
    public void setPerishable(boolean perishable) { this.perishable = perishable; }
    public int getShelfLifeDays() { return shelfLifeDays; }
    public void setShelfLifeDays(int shelfLifeDays) { this.shelfLifeDays = shelfLifeDays; }
    public boolean isColdChainRequired() { return coldChainRequired; }
    public void setColdChainRequired(boolean coldChainRequired) { this.coldChainRequired = coldChainRequired; }
}
