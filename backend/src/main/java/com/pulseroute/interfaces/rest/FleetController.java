package com.pulseroute.interfaces.rest;

import com.pulseroute.application.service.OperationalQueryService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/fleet")
public class FleetController {

    private final OperationalQueryService queryService;

    public FleetController(OperationalQueryService queryService) {
        this.queryService = queryService;
    }

    @GetMapping
    public List<Map<String, Object>> list(
            @RequestParam(required = false) String warehouseCode,
            @RequestParam(required = false) String status
    ) {
        return queryService.listFleet(warehouseCode, status);
    }
}
