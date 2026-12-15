package com.pulseroute.interfaces.rest;

import com.pulseroute.application.service.OptimizationService;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1")
public class OptimizationController {

    private final OptimizationService optimizationService;

    public OptimizationController(OptimizationService optimizationService) {
        this.optimizationService = optimizationService;
    }

    @PostMapping("/optimization/redistribute")
    public Map<String, Object> redistribute(@RequestBody Map<String, Object> body) {
        return optimizationService.redistribute(body);
    }

    @PostMapping("/optimization/mashhad-fixture")
    public Map<String, Object> mashhadFixture() {
        return optimizationService.runMashhadFixture();
    }

    @PostMapping("/optimization/routes")
    public Map<String, Object> routes(@RequestBody(required = false) Map<String, Object> body) {
        return optimizationService.optimizeRoutes(body != null ? body : Map.of());
    }

    @GetMapping("/scenarios")
    public List<Map<String, Object>> scenarios() {
        return optimizationService.listScenarios();
    }
}
