package com.pulseroute.infrastructure.persistence.entity;

import jakarta.persistence.*;
import java.time.Instant;
import java.time.LocalDate;

@Entity
@Table(name = "demand_forecasts")
public class DemandForecast {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "warehouse_code", length = 32, nullable = false)
    private String warehouseCode;

    @Column(name = "product_sku", length = 32, nullable = false)
    private String productSku;

    @Column(name = "horizon_days", nullable = false)
    private int horizonDays;

    @Column(name = "horizon_label", length = 16, nullable = false)
    private String horizonLabel;

    @Column(name = "predicted_demand_cartons", nullable = false)
    private int predictedDemandCartons;

    @Column(name = "lower_bound_cartons", nullable = false)
    private int lowerBoundCartons;

    @Column(name = "upper_bound_cartons", nullable = false)
    private int upperBoundCartons;

    @Column(name = "stockout_risk_score", nullable = false)
    private double stockoutRiskScore = 0.0;

    @Column(name = "stockout_risk_level", length = 16, nullable = false)
    private String stockoutRiskLevel = "LOW";

    @Column(name = "projected_shortage_cartons", nullable = false)
    private int projectedShortageCartons = 0;

    @Column(name = "model_provider", length = 32, nullable = false)
    private String modelProvider;

    @Column(name = "model_version", length = 64, nullable = false)
    private String modelVersion;

    @Column(name = "forecast_date", nullable = false)
    private LocalDate forecastDate;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt = Instant.now();

    public DemandForecast() {
    }

    public DemandForecast(String warehouseCode, String productSku, int horizonDays, String horizonLabel,
                          int predictedDemandCartons, int lowerBoundCartons, int upperBoundCartons,
                          double stockoutRiskScore, String stockoutRiskLevel, int projectedShortageCartons,
                          String modelProvider, String modelVersion, LocalDate forecastDate, Instant createdAt) {
        this.warehouseCode = warehouseCode;
        this.productSku = productSku;
        this.horizonDays = horizonDays;
        this.horizonLabel = horizonLabel;
        this.predictedDemandCartons = predictedDemandCartons;
        this.lowerBoundCartons = lowerBoundCartons;
        this.upperBoundCartons = upperBoundCartons;
        this.stockoutRiskScore = stockoutRiskScore;
        this.stockoutRiskLevel = stockoutRiskLevel;
        this.projectedShortageCartons = projectedShortageCartons;
        this.modelProvider = modelProvider;
        this.modelVersion = modelVersion;
        this.forecastDate = forecastDate;
        this.createdAt = createdAt;
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getWarehouseCode() { return warehouseCode; }
    public void setWarehouseCode(String warehouseCode) { this.warehouseCode = warehouseCode; }
    public String getProductSku() { return productSku; }
    public void setProductSku(String productSku) { this.productSku = productSku; }
    public int getHorizonDays() { return horizonDays; }
    public void setHorizonDays(int horizonDays) { this.horizonDays = horizonDays; }
    public String getHorizonLabel() { return horizonLabel; }
    public void setHorizonLabel(String horizonLabel) { this.horizonLabel = horizonLabel; }
    public int getPredictedDemandCartons() { return predictedDemandCartons; }
    public void setPredictedDemandCartons(int predictedDemandCartons) { this.predictedDemandCartons = predictedDemandCartons; }
    public int getLowerBoundCartons() { return lowerBoundCartons; }
    public void setLowerBoundCartons(int lowerBoundCartons) { this.lowerBoundCartons = lowerBoundCartons; }
    public int getUpperBoundCartons() { return upperBoundCartons; }
    public void setUpperBoundCartons(int upperBoundCartons) { this.upperBoundCartons = upperBoundCartons; }
    public double getStockoutRiskScore() { return stockoutRiskScore; }
    public void setStockoutRiskScore(double stockoutRiskScore) { this.stockoutRiskScore = stockoutRiskScore; }
    public String getStockoutRiskLevel() { return stockoutRiskLevel; }
    public void setStockoutRiskLevel(String stockoutRiskLevel) { this.stockoutRiskLevel = stockoutRiskLevel; }
    public int getProjectedShortageCartons() { return projectedShortageCartons; }
    public void setProjectedShortageCartons(int projectedShortageCartons) { this.projectedShortageCartons = projectedShortageCartons; }
    public String getModelProvider() { return modelProvider; }
    public void setModelProvider(String modelProvider) { this.modelProvider = modelProvider; }
    public String getModelVersion() { return modelVersion; }
    public void setModelVersion(String modelVersion) { this.modelVersion = modelVersion; }
    public LocalDate getForecastDate() { return forecastDate; }
    public void setForecastDate(LocalDate forecastDate) { this.forecastDate = forecastDate; }
    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
}
