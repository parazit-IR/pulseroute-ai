package com.pulseroute.domain.model;

public enum UserRole {
    ADMIN,
    LOGISTICS_MANAGER,
    WAREHOUSE_OPERATOR,
    ANALYST,
    AUDITOR;

    public boolean canApproveRecommendations() {
        return this == ADMIN || this == LOGISTICS_MANAGER;
    }

    public boolean canSwitchProviders() {
        return this == ADMIN;
    }

    public boolean canControlSimulation() {
        return this == ADMIN || this == LOGISTICS_MANAGER || this == ANALYST;
    }

    public boolean canMutateInventoryOrOrders() {
        return this == ADMIN || this == LOGISTICS_MANAGER || this == WAREHOUSE_OPERATOR;
    }

    public static UserRole fromString(String role) {
        if (role == null || role.isBlank()) {
            throw new IllegalArgumentException("Role cannot be blank");
        }
        return UserRole.valueOf(role.trim().toUpperCase());
    }
}
