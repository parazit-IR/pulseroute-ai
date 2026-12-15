package com.pulseroute.interfaces.rest;

import com.pulseroute.application.service.OperationalQueryService;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/alerts")
public class AlertController {

    private final OperationalQueryService queryService;

    public AlertController(OperationalQueryService queryService) {
        this.queryService = queryService;
    }

    @GetMapping
    public List<Map<String, Object>> list(
            @RequestParam(required = false) String severity,
            @RequestParam(required = false) String status
    ) {
        return queryService.listAlerts(severity, status);
    }

    @PostMapping("/{id}/acknowledge")
    public Map<String, Object> acknowledge(@PathVariable Long id) {
        return queryService.acknowledgeAlert(id);
    }
}
