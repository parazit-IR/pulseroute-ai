package com.pulseroute.interfaces.rest;

import com.pulseroute.application.service.OperationalQueryService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/api/v1/dashboard")
public class DashboardController {

    private final OperationalQueryService queryService;

    public DashboardController(OperationalQueryService queryService) {
        this.queryService = queryService;
    }

    @GetMapping("/summary")
    public Map<String, Object> summary() {
        return queryService.getDashboardSummary();
    }
}
