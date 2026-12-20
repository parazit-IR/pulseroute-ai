package com.pulseroute.domain.exception;

import java.util.List;
import java.util.Map;

public class PolicyConflictException extends DomainException {

    private final List<Map<String, Object>> conflicts;

    public PolicyConflictException(String message, List<Map<String, Object>> conflicts) {
        super("POLICY_CONFLICT", message);
        this.conflicts = conflicts != null ? conflicts : List.of();
    }

    public List<Map<String, Object>> getConflicts() {
        return conflicts;
    }
}
