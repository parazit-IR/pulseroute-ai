package com.pulseroute.infrastructure.persistence.entity;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "operational_alerts")
public class OperationalAlert {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "alert_code", length = 64, nullable = false, unique = true)
    private String alertCode;

    @Column(name = "alert_type", length = 32, nullable = false)
    private String alertType;

    @Column(name = "severity", length = 16, nullable = false)
    private String severity;

    @Column(name = "warehouse_code", length = 32)
    private String warehouseCode;

    @Column(name = "product_sku", length = 32)
    private String productSku;

    @Column(name = "title_en", length = 200, nullable = false)
    private String titleEn;

    @Column(name = "title_fa", length = 200, nullable = false)
    private String titleFa;

    @Column(name = "description_en", columnDefinition = "TEXT", nullable = false)
    private String descriptionEn;

    @Column(name = "description_fa", columnDefinition = "TEXT", nullable = false)
    private String descriptionFa;

    @Column(name = "metric_value")
    private Double metricValue;

    @Column(name = "threshold_value")
    private Double thresholdValue;

    @Column(name = "status", length = 24, nullable = false)
    private String status = "OPEN";

    @Column(name = "created_at", nullable = false)
    private Instant createdAt = Instant.now();

    @Column(name = "resolved_at")
    private Instant resolvedAt;

    public OperationalAlert() {
    }

    public OperationalAlert(String alertCode, String alertType, String severity,
                            String warehouseCode, String productSku,
                            String titleEn, String titleFa,
                            String descriptionEn, String descriptionFa,
                            Double metricValue, Double thresholdValue,
                            String status, Instant createdAt) {
        this.alertCode = alertCode;
        this.alertType = alertType;
        this.severity = severity;
        this.warehouseCode = warehouseCode;
        this.productSku = productSku;
        this.titleEn = titleEn;
        this.titleFa = titleFa;
        this.descriptionEn = descriptionEn;
        this.descriptionFa = descriptionFa;
        this.metricValue = metricValue;
        this.thresholdValue = thresholdValue;
        this.status = status;
        this.createdAt = createdAt;
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getAlertCode() { return alertCode; }
    public void setAlertCode(String alertCode) { this.alertCode = alertCode; }
    public String getAlertType() { return alertType; }
    public void setAlertType(String alertType) { this.alertType = alertType; }
    public String getSeverity() { return severity; }
    public void setSeverity(String severity) { this.severity = severity; }
    public String getWarehouseCode() { return warehouseCode; }
    public void setWarehouseCode(String warehouseCode) { this.warehouseCode = warehouseCode; }
    public String getProductSku() { return productSku; }
    public void setProductSku(String productSku) { this.productSku = productSku; }
    public String getTitleEn() { return titleEn; }
    public void setTitleEn(String titleEn) { this.titleEn = titleEn; }
    public String getTitleFa() { return titleFa; }
    public void setTitleFa(String titleFa) { this.titleFa = titleFa; }
    public String getDescriptionEn() { return descriptionEn; }
    public void setDescriptionEn(String descriptionEn) { this.descriptionEn = descriptionEn; }
    public String getDescriptionFa() { return descriptionFa; }
    public void setDescriptionFa(String descriptionFa) { this.descriptionFa = descriptionFa; }
    public Double getMetricValue() { return metricValue; }
    public void setMetricValue(Double metricValue) { this.metricValue = metricValue; }
    public Double getThresholdValue() { return thresholdValue; }
    public void setThresholdValue(Double thresholdValue) { this.thresholdValue = thresholdValue; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
    public Instant getResolvedAt() { return resolvedAt; }
    public void setResolvedAt(Instant resolvedAt) { this.resolvedAt = resolvedAt; }
}
