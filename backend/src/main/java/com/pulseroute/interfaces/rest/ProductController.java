package com.pulseroute.interfaces.rest;

import com.pulseroute.application.service.OperationalQueryService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/api/v1/products")
public class ProductController {

    private final OperationalQueryService queryService;

    public ProductController(OperationalQueryService queryService) {
        this.queryService = queryService;
    }

    @GetMapping
    public Map<String, Object> list(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "50") int size,
            @RequestParam(required = false) String category,
            @RequestParam(required = false) String search
    ) {
        return queryService.listProducts(page, size, category, search);
    }
}
