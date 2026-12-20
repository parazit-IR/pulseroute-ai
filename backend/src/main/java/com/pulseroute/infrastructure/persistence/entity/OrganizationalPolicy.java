package com.pulseroute.infrastructure.persistence.entity;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "organizational_policies")
public class OrganizationalPolicy {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "policy_code", length = 64, nullable = false, unique = true)
    private String policyCode;

    @Column(name = "source_document_code", length = 64)
    private String sourceDocumentCode;

    @Column(name = "source_document_version", length = 32)
    private String sourceDocumentVersion;

    @Column(name = "original_rule", columnDefinition = "TEXT", nullable = false)
    private String originalRule;

    @Column(name = "title_en", length = 255, nullable = false)
    private String titleEn;

    @Column(name = "title_fa", length = 255)
    private String titleFa;

    @Column(name = "policy_type", length = 64, nullable = false)
    private String policyType;

    @Column(name = "warehouse_codes_json", columnDefinition = "TEXT", nullable = false)
    private String warehouseCodesJson;

    @Column(name = "action", length = 32, nullable = false)
    private String action;

    @Column(name = "priority", length = 32, nullable = false)
    private String priority;

    @Column(name = "scope", length = 64, nullable = false)
    private String scope;

    @Column(name = "status", length = 32, nullable = false)
    private String status;

    @Column(name = "policy_version", nullable = false)
    private int policyVersion = 1;

    @Column(name = "effective_from", nullable = false)
    private Instant effectiveFrom = Instant.now();

    @Column(name = "effective_until")
    private Instant effectiveUntil;

    @Column(name = "created_by", length = 100, nullable = false)
    private String createdBy;

    @Column(name = "approved_by", length = 100)
    private String approvedBy;

    @Column(name = "approved_at")
    private Instant approvedAt;

    @Column(name = "activated_by", length = 100)
    private String activatedBy;

    @Column(name = "activated_at")
    private Instant activatedAt;

    @Column(name = "deactivated_by", length = 100)
    private String deactivatedBy;

    @Column(name = "deactivated_at")
    private Instant deactivatedAt;

    @Column(name = "deactivation_reason", columnDefinition = "TEXT")
    private String deactivationReason;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt = Instant.now();

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt = Instant.now();

    @Version
    @Column(name = "version", nullable = false)
    private Long version = 0L;

    public OrganizationalPolicy() {
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getPolicyCode() { return policyCode; }
    public void setPolicyCode(String policyCode) { this.policyCode = policyCode; }
    public String getSourceDocumentCode() { return sourceDocumentCode; }
    public void setSourceDocumentCode(String sourceDocumentCode) { this.sourceDocumentCode = sourceDocumentCode; }
    public String getSourceDocumentVersion() { return sourceDocumentVersion; }
    public void setSourceDocumentVersion(String sourceDocumentVersion) { this.sourceDocumentVersion = sourceDocumentVersion; }
    public String getOriginalRule() { return originalRule; }
    public void setOriginalRule(String originalRule) { this.originalRule = originalRule; }
    public String getTitleEn() { return titleEn; }
    public void setTitleEn(String titleEn) { this.titleEn = titleEn; }
    public String getTitleFa() { return titleFa; }
    public void setTitleFa(String titleFa) { this.titleFa = titleFa; }
    public String getPolicyType() { return policyType; }
    public void setPolicyType(String policyType) { this.policyType = policyType; }
    public String getWarehouseCodesJson() { return warehouseCodesJson; }
    public void setWarehouseCodesJson(String warehouseCodesJson) { this.warehouseCodesJson = warehouseCodesJson; }
    public String getAction() { return action; }
    public void setAction(String action) { this.action = action; }
    public String getPriority() { return priority; }
    public void setPriority(String priority) { this.priority = priority; }
    public String getScope() { return scope; }
    public void setScope(String scope) { this.scope = scope; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public int getPolicyVersion() { return policyVersion; }
    public void setPolicyVersion(int policyVersion) { this.policyVersion = policyVersion; }
    public Instant getEffectiveFrom() { return effectiveFrom; }
    public void setEffectiveFrom(Instant effectiveFrom) { this.effectiveFrom = effectiveFrom; }
    public Instant getEffectiveUntil() { return effectiveUntil; }
    public void setEffectiveUntil(Instant effectiveUntil) { this.effectiveUntil = effectiveUntil; }
    public String getCreatedBy() { return createdBy; }
    public void setCreatedBy(String createdBy) { this.createdBy = createdBy; }
    public String getApprovedBy() { return approvedBy; }
    public void setApprovedBy(String approvedBy) { this.approvedBy = approvedBy; }
    public Instant getApprovedAt() { return approvedAt; }
    public void setApprovedAt(Instant approvedAt) { this.approvedAt = approvedAt; }
    public String getActivatedBy() { return activatedBy; }
    public void setActivatedBy(String activatedBy) { this.activatedBy = activatedBy; }
    public Instant getActivatedAt() { return activatedAt; }
    public void setActivatedAt(Instant activatedAt) { this.activatedAt = activatedAt; }
    public String getDeactivatedBy() { return deactivatedBy; }
    public void setDeactivatedBy(String deactivatedBy) { this.deactivatedBy = deactivatedBy; }
    public Instant getDeactivatedAt() { return deactivatedAt; }
    public void setDeactivatedAt(Instant deactivatedAt) { this.deactivatedAt = deactivatedAt; }
    public String getDeactivationReason() { return deactivationReason; }
    public void setDeactivationReason(String deactivationReason) { this.deactivationReason = deactivationReason; }
    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(Instant updatedAt) { this.updatedAt = updatedAt; }
    public Long getVersion() { return version; }
    public void setVersion(Long version) { this.version = version; }
}
