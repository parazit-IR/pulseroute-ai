package com.pulseroute.domain.model;

import com.pulseroute.domain.exception.ForbiddenOperationException;
import com.pulseroute.domain.exception.InvalidStateTransitionException;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ApprovalPolicyGuardTest {

    @Test
    void validEightStateLifecycleTransitionsSucceed() {
        assertTrue(RecommendationStatus.DRAFT.canTransitionTo(RecommendationStatus.PENDING_APPROVAL));
        assertTrue(RecommendationStatus.DRAFT.canTransitionTo(RecommendationStatus.CANCELLED));

        assertTrue(RecommendationStatus.PENDING_APPROVAL.canTransitionTo(RecommendationStatus.APPROVED));
        assertTrue(RecommendationStatus.PENDING_APPROVAL.canTransitionTo(RecommendationStatus.REJECTED));
        assertTrue(RecommendationStatus.PENDING_APPROVAL.canTransitionTo(RecommendationStatus.CANCELLED));

        assertTrue(RecommendationStatus.APPROVED.canTransitionTo(RecommendationStatus.EXECUTING));
        assertTrue(RecommendationStatus.APPROVED.canTransitionTo(RecommendationStatus.CANCELLED));

        assertTrue(RecommendationStatus.EXECUTING.canTransitionTo(RecommendationStatus.EXECUTED));
        assertTrue(RecommendationStatus.EXECUTING.canTransitionTo(RecommendationStatus.FAILED));
    }

    @Test
    void invalidStateTransitionsThrowException() {
        assertThrows(InvalidStateTransitionException.class,
                () -> RecommendationStatus.DRAFT.assertCanTransitionTo(RecommendationStatus.EXECUTED));
        assertThrows(InvalidStateTransitionException.class,
                () -> RecommendationStatus.PENDING_APPROVAL.assertCanTransitionTo(RecommendationStatus.EXECUTED));
        assertThrows(InvalidStateTransitionException.class,
                () -> RecommendationStatus.EXECUTED.assertCanTransitionTo(RecommendationStatus.CANCELLED));
        assertThrows(InvalidStateTransitionException.class,
                () -> RecommendationStatus.REJECTED.assertCanTransitionTo(RecommendationStatus.APPROVED));
        assertThrows(InvalidStateTransitionException.class,
                () -> RecommendationStatus.FAILED.assertCanTransitionTo(RecommendationStatus.EXECUTING));
        assertThrows(InvalidStateTransitionException.class,
                () -> RecommendationStatus.CANCELLED.assertCanTransitionTo(RecommendationStatus.PENDING_APPROVAL));

        assertTrue(RecommendationStatus.EXECUTED.isTerminal());
        assertTrue(RecommendationStatus.REJECTED.isTerminal());
        assertTrue(RecommendationStatus.FAILED.isTerminal());
        assertTrue(RecommendationStatus.CANCELLED.isTerminal());
    }

    @Test
    void logisticsManagerAndAdminCanApproveAiRecommendations() {
        assertDoesNotThrow(() -> ApprovalPolicyGuard.assertCanDecideRecommendation(
                "manager", "LOGISTICS_MANAGER", "ai-agent", true));
        assertDoesNotThrow(() -> ApprovalPolicyGuard.assertCanDecideRecommendation(
                "admin", "ADMIN", "ai-agent", true));
    }

    @Test
    void aiSelfApprovalIsStrictlyProhibited() {
        ForbiddenOperationException ex1 = assertThrows(ForbiddenOperationException.class,
                () -> ApprovalPolicyGuard.assertCanDecideRecommendation("ai-agent", "ADMIN", "ai-agent", true));
        assertEquals("AI_SELF_APPROVAL_PROHIBITED", ex1.getErrorCode());

        ForbiddenOperationException ex2 = assertThrows(ForbiddenOperationException.class,
                () -> ApprovalPolicyGuard.assertCanDecideRecommendation("bot", "AI_AGENT", "bot", true));
        assertEquals("AI_SELF_APPROVAL_PROHIBITED", ex2.getErrorCode());

        ForbiddenOperationException ex3 = assertThrows(ForbiddenOperationException.class,
                () -> ApprovalPolicyGuard.assertCanDecideRecommendation("manager", "LOGISTICS_MANAGER", "manager", true));
        assertEquals("AI_SELF_APPROVAL_PROHIBITED", ex3.getErrorCode());
    }

    @Test
    void nonApproverRolesAndNonAdminSelfApprovalAreBlocked() {
        assertThrows(ForbiddenOperationException.class,
                () -> ApprovalPolicyGuard.assertCanDecideRecommendation("operator", "WAREHOUSE_OPERATOR", "ai-agent", true));
        assertThrows(ForbiddenOperationException.class,
                () -> ApprovalPolicyGuard.assertCanDecideRecommendation("analyst", "ANALYST", "ai-agent", true));
        assertThrows(ForbiddenOperationException.class,
                () -> ApprovalPolicyGuard.assertCanDecideRecommendation("auditor", "AUDITOR", "ai-agent", true));

        ForbiddenOperationException selfApprove = assertThrows(ForbiddenOperationException.class,
                () -> ApprovalPolicyGuard.assertCanDecideRecommendation("manager", "LOGISTICS_MANAGER", "manager", false));
        assertEquals("SELF_APPROVAL_PROHIBITED", selfApprove.getErrorCode());
    }
}
