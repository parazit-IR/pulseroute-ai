package com.pulseroute.domain.model;

import com.pulseroute.domain.exception.ForbiddenOperationException;

public final class ApprovalPolicyGuard {

    private ApprovalPolicyGuard() {
    }

    public static void assertCanDecideRecommendation(
            String actorUsername,
            String actorRoleRaw,
            String createdBy,
            boolean createdByAi
    ) {
        if (actorUsername == null || actorUsername.isBlank()) {
            throw new ForbiddenOperationException("FORBIDDEN_APPROVAL", "Unauthenticated actor cannot approve or reject");
        }
        if ("ai-agent".equalsIgnoreCase(actorUsername.trim()) || "AI_AGENT".equalsIgnoreCase(actorRoleRaw)) {
            throw new ForbiddenOperationException("AI_SELF_APPROVAL_PROHIBITED",
                    "AI agent identities are strictly prohibited from authorizing recommendations");
        }
        UserRole role;
        try {
            role = UserRole.fromString(actorRoleRaw);
        } catch (IllegalArgumentException ex) {
            throw new ForbiddenOperationException("FORBIDDEN_APPROVAL",
                    "Role " + actorRoleRaw + " is not authorized to approve or reject recommendations");
        }
        if (!role.canApproveRecommendations()) {
            throw new ForbiddenOperationException("FORBIDDEN_APPROVAL",
                    "Role " + role.name() + " is not authorized to approve or reject recommendations; requires LOGISTICS_MANAGER or ADMIN");
        }
        if (createdByAi && actorUsername.trim().equalsIgnoreCase(createdBy)) {
            throw new ForbiddenOperationException("AI_SELF_APPROVAL_PROHIBITED",
                    "AI-generated recommendation cannot be self-approved by its creator identity");
        }
        if (role != UserRole.ADMIN && createdBy != null && actorUsername.trim().equalsIgnoreCase(createdBy.trim())) {
            throw new ForbiddenOperationException("SELF_APPROVAL_PROHIBITED",
                    "Non-admin creator '" + actorUsername + "' cannot self-approve their own recommendation");
        }
    }
}
