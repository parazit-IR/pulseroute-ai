package com.pulseroute.interfaces.rest;

import com.pulseroute.application.service.SimulationService;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/v1/simulation")
public class SimulationController {

    private final SimulationService simulationService;

    public SimulationController(SimulationService simulationService) {
        this.simulationService = simulationService;
    }

    @GetMapping("/status")
    public Map<String, Object> status() {
        return simulationService.getStatus();
    }

    @PostMapping("/control")
    public Map<String, Object> control(@RequestBody Map<String, Object> body) {
        return simulationService.control(body);
    }
}
