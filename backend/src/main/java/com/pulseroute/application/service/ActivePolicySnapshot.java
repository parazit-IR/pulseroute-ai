package com.pulseroute.application.service;

import java.time.Instant;
import java.util.List;

public record ActivePolicySnapshot(
        String policyCode,
        int policyVersion,
        String sourceDocumentCode,
        String sourceDocumentVersion,
        String titleEn,
        String titleFa,
        String originalRule,
        String policyType,
        List<String> warehouseCodes,
        String action,
        String priority,
        String scope,
        String status,
        Instant effectiveFrom,
        Instant effectiveUntil
) {
    public boolean isEffectiveAt(Instant now) {
        if (effectiveFrom != null && effectiveFrom.isAfter(now)) {
            return false;
        }
        return effectiveUntil == null || effectiveUntil.isAfter(now);
    }

    public boolean isMandatoryOutboundBlock() {
        return "ACTIVE".equalsIgnoreCase(status)
                && "MANDATORY".equalsIgnoreCase(priority)
                && "DENY".equalsIgnoreCase(action)
                && "WAREHOUSE_OUTBOUND_BLOCK".equalsIgnoreCase(policyType);
    }

    public boolean appliesToScope(String operationScope) {
        if (operationScope == null || operationScope.isBlank()) {
            return true;
        }
        if ("ALL_OUTBOUND_GOODS".equalsIgnoreCase(scope) || "ALL_OUTBOUND_GOODS".equalsIgnoreCase(operationScope)) {
            return true;
        }
        return scope.equalsIgnoreCase(operationScope);
    }
}
