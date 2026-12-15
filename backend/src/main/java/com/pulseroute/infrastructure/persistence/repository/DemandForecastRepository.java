package com.pulseroute.infrastructure.persistence.repository;

import com.pulseroute.infrastructure.persistence.entity.DemandForecast;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface DemandForecastRepository extends JpaRepository<DemandForecast, Long> {
    List<DemandForecast> findByWarehouseCode(String warehouseCode);
    List<DemandForecast> findByProductSku(String productSku);
    List<DemandForecast> findByWarehouseCodeAndProductSku(String warehouseCode, String productSku);
    List<DemandForecast> findByHorizonDays(int horizonDays);
    Optional<DemandForecast> findFirstByWarehouseCodeAndProductSkuAndHorizonDaysOrderByCreatedAtDesc(
            String warehouseCode, String productSku, int horizonDays
    );
}
