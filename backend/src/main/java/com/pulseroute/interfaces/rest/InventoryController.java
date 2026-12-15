package com.pulseroute.interfaces.rest;

import com.pulseroute.application.service.OperationalQueryService;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/v1/inventory")
public class InventoryController {

    private final OperationalQueryService queryService;

    public InventoryController(OperationalQueryService queryService) {
        this.queryService = queryService;
    }

    @GetMapping
    public Map<String, Object> list(
            @RequestParam(required = false) String warehouseCode,
            @RequestParam(required = false) String productSku,
            @RequestParam(defaultValue = "false") boolean riskOnly,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "50") int size
    ) {
        return queryService.listInventory(warehouseCode, productSku, riskOnly, page, size);
    }

    @PostMapping("/import-csv")
    public Map<String, Object> importCsv(@RequestBody Map<String, Object> body) {
        String csvContent = body.get("csvContent") != null ? body.get("csvContent").toString() : "";
        return queryService.importInventoryCsv(csvContent);
    }
}
