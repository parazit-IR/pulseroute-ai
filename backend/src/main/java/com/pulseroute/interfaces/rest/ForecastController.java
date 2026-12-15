package com.pulseroute.interfaces.rest;

import com.pulseroute.application.service.ForecastService;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/v1/forecasts")
public class ForecastController {

    private final ForecastService forecastService;

    public ForecastController(ForecastService forecastService) {
        this.forecastService = forecastService;
    }

    @GetMapping
    public Map<String, Object> list(
            @RequestParam(required = false) String warehouseCode,
            @RequestParam(required = false) String productSku
    ) {
        return forecastService.getForecasts(warehouseCode, productSku);
    }

    @PostMapping("/train")
    public Map<String, Object> train() {
        return forecastService.trainForecasts();
    }
}
