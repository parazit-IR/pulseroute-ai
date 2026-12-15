package com.pulseroute.interfaces.rest;

import com.pulseroute.application.service.OperationalQueryService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/warehouses")
public class WarehouseController {

    private final OperationalQueryService queryService;

    public WarehouseController(OperationalQueryService queryService) {
        this.queryService = queryService;
    }

    @GetMapping
    public List<Map<String, Object>> list() {
        return queryService.listWarehouses();
    }

    @GetMapping("/map-geojson")
    public Map<String, Object> mapGeoJson() {
        return queryService.getWarehousesMapGeoJson();
    }

    @GetMapping("/{code}")
    public Map<String, Object> getByCode(@PathVariable String code) {
        return queryService.getWarehouseDetail(code);
    }
}
