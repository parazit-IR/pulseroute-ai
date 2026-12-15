package com.pulseroute.interfaces.rest;

import com.pulseroute.application.service.RecommendationApprovalService;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/v1/approvals")
public class ApprovalController {

    private final RecommendationApprovalService service;

    public ApprovalController(RecommendationApprovalService service) {
        this.service = service;
    }

    @GetMapping
    public Map<String, Object> getApprovals() {
        return service.getApprovalsView();
    }

    @PostMapping("/{recommendationId}/approve")
    public Map<String, Object> approve(
            @PathVariable Long recommendationId,
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @RequestBody(required = false) Map<String, Object> body
    ) {
        Long expectedVersion = null;
        String comment = null;
        if (body != null) {
            if (body.get("expectedVersion") instanceof Number n) {
                expectedVersion = n.longValue();
            }
            if (body.get("comment") != null) {
                comment = body.get("comment").toString();
            }
        }
        return service.approveAndExecute(recommendationId, expectedVersion, comment, idempotencyKey);
    }

    @PostMapping("/{recommendationId}/reject")
    public Map<String, Object> reject(
            @PathVariable Long recommendationId,
            @RequestBody(required = false) Map<String, Object> body
    ) {
        Long expectedVersion = null;
        String reason = null;
        if (body != null) {
            if (body.get("expectedVersion") instanceof Number n) {
                expectedVersion = n.longValue();
            }
            if (body.get("reason") != null) {
                reason = body.get("reason").toString();
            }
        }
        return service.rejectRecommendation(recommendationId, expectedVersion, reason);
    }
}
