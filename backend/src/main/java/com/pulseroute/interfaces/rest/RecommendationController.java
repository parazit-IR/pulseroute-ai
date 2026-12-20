package com.pulseroute.interfaces.rest;

import com.pulseroute.application.service.RecommendationApprovalService;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/recommendations")
public class RecommendationController {

    private final RecommendationApprovalService service;

    public RecommendationController(RecommendationApprovalService service) {
        this.service = service;
    }

    @GetMapping
    public List<Map<String, Object>> list(@RequestParam(required = false) String status) {
        return service.listRecommendations(status);
    }

    @PostMapping
    public Map<String, Object> create(@RequestBody Map<String, Object> body) {
        return service.createRecommendation(body);
    }

    @PostMapping("/{id}/submit")
    public Map<String, Object> submit(@PathVariable Long id) {
        return service.submitRecommendation(id);
    }

    @PostMapping("/{id}/reserve")
    public Map<String, Object> reserve(@PathVariable Long id) {
        return service.reserveRecommendation(id);
    }

    @PostMapping("/{id}/cancel")
    public Map<String, Object> cancel(
            @PathVariable Long id,
            @RequestBody(required = false) Map<String, Object> body
    ) {
        String reason = body != null && body.get("reason") != null ? body.get("reason").toString() : null;
        return service.cancelRecommendation(id, reason);
    }
}
