package com.pulseroute.infrastructure.persistence.entity;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "policy_epoch_fence")
public class PolicyEpochFence {

    @Id
    @Column(name = "id")
    private Integer id;

    @Column(name = "policy_epoch", nullable = false)
    private long policyEpoch = 1L;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt = Instant.now();

    public PolicyEpochFence() {
    }

    public PolicyEpochFence(Integer id, long policyEpoch, Instant updatedAt) {
        this.id = id;
        this.policyEpoch = policyEpoch;
        this.updatedAt = updatedAt;
    }

    public Integer getId() { return id; }
    public void setId(Integer id) { this.id = id; }
    public long getPolicyEpoch() { return policyEpoch; }
    public void setPolicyEpoch(long policyEpoch) { this.policyEpoch = policyEpoch; }
    public Instant getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(Instant updatedAt) { this.updatedAt = updatedAt; }
}
