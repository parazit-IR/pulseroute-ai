package com.pulseroute.interfaces.rest;

import com.pulseroute.application.service.ProviderManagementService;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/v1/providers")
public class ProviderController {

    private final ProviderManagementService providerService;

    public ProviderController(ProviderManagementService providerService) {
        this.providerService = providerService;
    }

    @GetMapping
    public Map<String, Object> list() {
        return providerService.getProvidersStatus();
    }

    @PostMapping("/switch")
    public Map<String, Object> switchProviders(@RequestBody Map<String, Object> body) {
        return providerService.switchProviders(body);
    }
}
