package com.pulseroute.application.service;

import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.*;

@Service
public class PolicyConflictDetector {

    public List<Map<String, Object>> detectConflicts(
            ActivePolicySnapshot candidate,
            List<ActivePolicySnapshot> activePolicies
    ) {
        if (candidate == null || activePolicies == null || activePolicies.isEmpty()) {
            return List.of();
        }
        List<Map<String, Object>> conflicts = new ArrayList<>();
        Set<String> candidateWh = new HashSet<>(candidate.warehouseCodes());

        for (ActivePolicySnapshot existing : activePolicies) {
            if (existing.policyCode().equalsIgnoreCase(candidate.policyCode())) {
                continue;
            }
            if (!"ACTIVE".equalsIgnoreCase(existing.status())) {
                continue;
            }
            if (existing.action().equalsIgnoreCase(candidate.action())) {
                continue;
            }
            if (!scopesOverlap(candidate.scope(), existing.scope())) {
                continue;
            }
            if (!windowsOverlap(candidate.effectiveFrom(), candidate.effectiveUntil(),
                    existing.effectiveFrom(), existing.effectiveUntil())) {
                continue;
            }
            List<String> overlappingWarehouses = existing.warehouseCodes().stream()
                    .filter(candidateWh::contains)
                    .sorted()
                    .toList();
            if (overlappingWarehouses.isEmpty()) {
                continue;
            }

            Map<String, Object> conflict = new LinkedHashMap<>();
            conflict.put("conflictingPolicyCode", existing.policyCode());
            conflict.put("conflictingPolicyVersion", existing.policyVersion());
            conflict.put("conflictingAction", existing.action());
            conflict.put("candidateAction", candidate.action());
            conflict.put("overlappingWarehouses", overlappingWarehouses);
            conflict.put("candidateScope", candidate.scope());
            conflict.put("existingScope", existing.scope());
            conflict.put("reason", "Opposing action (" + candidate.action() + " vs " + existing.action()
                    + ") on warehouse(s) " + String.join(", ", overlappingWarehouses)
                    + " within overlapping effective window and scope");
            conflicts.add(conflict);
        }

        return conflicts;
    }

    private boolean scopesOverlap(String scopeA, String scopeB) {
        if ("ALL_OUTBOUND_GOODS".equalsIgnoreCase(scopeA) || "ALL_OUTBOUND_GOODS".equalsIgnoreCase(scopeB)) {
            return true;
        }
        return scopeA != null && scopeA.equalsIgnoreCase(scopeB);
    }

    private boolean windowsOverlap(Instant startA, Instant endA, Instant startB, Instant endB) {
        Instant aStart = startA != null ? startA : Instant.MIN;
        Instant bStart = startB != null ? startB : Instant.MIN;
        boolean aBeforeBEnd = (endB == null) || aStart.isBefore(endB);
        boolean bBeforeAEnd = (endA == null) || bStart.isBefore(endA);
        return aBeforeBEnd && bBeforeAEnd;
    }
}
