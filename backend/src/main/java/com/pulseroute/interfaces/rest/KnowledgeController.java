package com.pulseroute.interfaces.rest;

import com.pulseroute.application.service.KnowledgeService;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/knowledge")
public class KnowledgeController {

    private final KnowledgeService knowledgeService;

    public KnowledgeController(KnowledgeService knowledgeService) {
        this.knowledgeService = knowledgeService;
    }

    @GetMapping("/documents")
    public List<Map<String, Object>> listDocuments() {
        return knowledgeService.listDocuments();
    }

    @PostMapping("/documents")
    public Map<String, Object> ingestDocument(@RequestBody Map<String, Object> body) {
        return knowledgeService.ingestDocument(body);
    }

    @PostMapping("/search")
    public Map<String, Object> search(@RequestBody Map<String, Object> body) {
        String query = body.get("query") != null ? body.get("query").toString() : "";
        int topK = body.get("topK") instanceof Number n ? n.intValue() : 4;
        return knowledgeService.search(query, topK);
    }

    @PostMapping("/reindex")
    public Map<String, Object> reindex() {
        return knowledgeService.reindex();
    }
}
