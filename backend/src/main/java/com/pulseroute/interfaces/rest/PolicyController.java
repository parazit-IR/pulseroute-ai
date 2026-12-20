package com.pulseroute.interfaces.rest;

import com.pulseroute.application.service.OrganizationalPolicyService;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/policies")
public class PolicyController {

    private final OrganizationalPolicyService policyService;

    public PolicyController(OrganizationalPolicyService policyService) {
        this.policyService = policyService;
    }

    @GetMapping
    public List<Map<String, Object>> list(
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String sourceDocumentCode,
            @RequestParam(required = false) String warehouseCode
    ) {
        return policyService.listPolicies(status, sourceDocumentCode, warehouseCode);
    }

    @GetMapping("/active")
    public List<Map<String, Object>> active() {
        return policyService.getActivePolicies();
    }

    @GetMapping("/audit")
    public List<Map<String, Object>> audit() {
        return policyService.getPolicyAudit();
    }

    @GetMapping("/{policyCode}")
    public Map<String, Object> getOne(@PathVariable String policyCode) {
        return policyService.getPolicyWithHistory(policyCode);
    }

    @PostMapping
    public Map<String, Object> createDraft(@RequestBody Map<String, Object> body) {
        return policyService.createDraftPolicy(body);
    }

    @PostMapping("/extract")
    public List<Map<String, Object>> extract(@RequestBody Map<String, Object> body) {
        String docCode = body != null && body.get("docCode") != null ? body.get("docCode").toString() : null;
        return policyService.extractFromDocument(docCode);
    }

    @PutMapping("/{policyCode}")
    public Map<String, Object> updateVersion(
            @PathVariable String policyCode,
            @RequestBody Map<String, Object> body
    ) {
        return policyService.updatePolicyVersion(policyCode, body);
    }

    @PostMapping("/{policyCode}/approve")
    public Map<String, Object> approve(
            @PathVariable String policyCode,
            @RequestBody(required = false) Map<String, Object> body
    ) {
        String comment = body != null && body.get("comment") != null ? body.get("comment").toString() : null;
        return policyService.approvePolicy(policyCode, comment);
    }

    @PostMapping("/{policyCode}/activate")
    public Map<String, Object> activate(
            @PathVariable String policyCode,
            @RequestBody(required = false) Map<String, Object> body
    ) {
        String comment = body != null && body.get("comment") != null ? body.get("comment").toString() : null;
        return policyService.activatePolicy(policyCode, comment);
    }

    @PostMapping("/{policyCode}/deactivate")
    public Map<String, Object> deactivate(
            @PathVariable String policyCode,
            @RequestBody(required = false) Map<String, Object> body
    ) {
        String reason = body != null && body.get("reason") != null ? body.get("reason").toString() : null;
        return policyService.deactivatePolicy(policyCode, reason);
    }
}
