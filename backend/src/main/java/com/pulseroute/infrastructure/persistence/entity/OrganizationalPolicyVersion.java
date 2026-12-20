package com.pulseroute.infrastructure.persistence.entity;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "organizational_policy_versions")
public class OrganizationalPolicyVersion {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "policy_code", length = 64, nullable = false)
    private String policyCode;

    @Column(name = "policy_version", nullable = false)
    private int policyVersion;

    @Column(name = "status", length = 32, nullable = false)
    private String status;

    @Column(name = "snapshot_json", columnDefinition = "TEXT", nullable = false)
    private String snapshotJson;

    @Column(name = "change_action", length = 64, nullable = false)
    private String changeAction;

    @Column(name = "changed_by", length = 100, nullable = false)
    private String changedBy;

    @Column(name = "comment", columnDefinition = "TEXT")
    private String comment;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt = Instant.now();

    public OrganizationalPolicyVersion() {
    }

    public OrganizationalPolicyVersion(String policyCode, int policyVersion, String status,
                                       String snapshotJson, String changeAction, String changedBy,
                                       String comment, Instant createdAt) {
        this.policyCode = policyCode;
        this.policyVersion = policyVersion;
        this.status = status;
        this.snapshotJson = snapshotJson;
        this.changeAction = changeAction;
        this.changedBy = changedBy;
        this.comment = comment;
        this.createdAt = createdAt;
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getPolicyCode() { return policyCode; }
    public void setPolicyCode(String policyCode) { this.policyCode = policyCode; }
    public int getPolicyVersion() { return policyVersion; }
    public void setPolicyVersion(int policyVersion) { this.policyVersion = policyVersion; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public String getSnapshotJson() { return snapshotJson; }
    public void setSnapshotJson(String snapshotJson) { this.snapshotJson = snapshotJson; }
    public String getChangeAction() { return changeAction; }
    public void setChangeAction(String changeAction) { this.changeAction = changeAction; }
    public String getChangedBy() { return changedBy; }
    public void setChangedBy(String changedBy) { this.changedBy = changedBy; }
    public String getComment() { return comment; }
    public void setComment(String comment) { this.comment = comment; }
    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
}
