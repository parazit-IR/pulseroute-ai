package com.pulseroute.infrastructure.persistence.entity;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "approval_records")
public class ApprovalRecord {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "recommendation_id", nullable = false)
    private Long recommendationId;

    @Column(name = "action", length = 24, nullable = false)
    private String action;

    @Column(name = "actor_username", length = 64, nullable = false)
    private String actorUsername;

    @Column(name = "actor_role", length = 40, nullable = false)
    private String actorRole;

    @Column(name = "comment", columnDefinition = "TEXT")
    private String comment;

    @Column(name = "recommendation_version", nullable = false)
    private long recommendationVersion;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt = Instant.now();

    public ApprovalRecord() {
    }

    public ApprovalRecord(Long recommendationId, String action, String actorUsername,
                          String actorRole, String comment, long recommendationVersion, Instant createdAt) {
        this.recommendationId = recommendationId;
        this.action = action;
        this.actorUsername = actorUsername;
        this.actorRole = actorRole;
        this.comment = comment;
        this.recommendationVersion = recommendationVersion;
        this.createdAt = createdAt;
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public Long getRecommendationId() { return recommendationId; }
    public void setRecommendationId(Long recommendationId) { this.recommendationId = recommendationId; }
    public String getAction() { return action; }
    public void setAction(String action) { this.action = action; }
    public String getActorUsername() { return actorUsername; }
    public void setActorUsername(String actorUsername) { this.actorUsername = actorUsername; }
    public String getActorRole() { return actorRole; }
    public void setActorRole(String actorRole) { this.actorRole = actorRole; }
    public String getComment() { return comment; }
    public void setComment(String comment) { this.comment = comment; }
    public long getRecommendationVersion() { return recommendationVersion; }
    public void setRecommendationVersion(long recommendationVersion) { this.recommendationVersion = recommendationVersion; }
    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
}
