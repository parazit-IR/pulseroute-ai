package com.pulseroute.interfaces.rest;

import com.pulseroute.application.service.AgentService;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/agent")
public class AgentController {

    private final AgentService agentService;

    public AgentController(AgentService agentService) {
        this.agentService = agentService;
    }

    @PostMapping("/query")
    public Map<String, Object> query(@RequestBody Map<String, Object> body) {
        return agentService.query(body);
    }

    @GetMapping("/traces")
    public List<Map<String, Object>> traces() {
        return agentService.listTraces();
    }
}
