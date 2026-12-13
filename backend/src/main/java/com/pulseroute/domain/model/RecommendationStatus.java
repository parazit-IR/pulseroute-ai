package com.pulseroute.domain.model;

import com.pulseroute.domain.exception.InvalidStateTransitionException;

import java.util.EnumSet;
import java.util.Set;

/**
 * Strict 8-state Human-in-the-Loop Recommendation Lifecycle.
 */
public enum RecommendationStatus {
    DRAFT,
    PENDING_APPROVAL,
    APPROVED,
    REJECTED,
    EXECUTING,
    EXECUTED,
    FAILED,
    CANCELLED;

    public Set<RecommendationStatus> allowedNextStates() {
        return switch (this) {
            case DRAFT -> EnumSet.of(PENDING_APPROVAL, CANCELLED);
            case PENDING_APPROVAL -> EnumSet.of(APPROVED, REJECTED, CANCELLED);
            case APPROVED -> EnumSet.of(EXECUTING, CANCELLED);
            case EXECUTING -> EnumSet.of(EXECUTED, FAILED);
            case REJECTED, EXECUTED, FAILED, CANCELLED -> EnumSet.noneOf(RecommendationStatus.class);
        };
    }

    public boolean canTransitionTo(RecommendationStatus target) {
        return target != null && allowedNextStates().contains(target);
    }

    public void assertCanTransitionTo(RecommendationStatus target) {
        if (!canTransitionTo(target)) {
            throw new InvalidStateTransitionException(this.name(), target == null ? "NULL" : target.name());
        }
    }

    public boolean isTerminal() {
        return allowedNextStates().isEmpty();
    }

    public static RecommendationStatus fromString(String value) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException("Recommendation status cannot be blank");
        }
        return RecommendationStatus.valueOf(value.trim().toUpperCase());
    }
}
