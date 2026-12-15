package com.pulseroute.infrastructure.persistence.repository;

import com.pulseroute.infrastructure.persistence.entity.OperationalAlert;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface OperationalAlertRepository extends JpaRepository<OperationalAlert, Long> {
    Optional<OperationalAlert> findByAlertCode(String alertCode);
    List<OperationalAlert> findAllByOrderByCreatedAtDesc();
    List<OperationalAlert> findByStatusOrderByCreatedAtDesc(String status);
    List<OperationalAlert> findByWarehouseCodeAndProductSkuAndStatus(String warehouseCode, String productSku, String status);
    long countByStatusAndSeverity(String status, String severity);
}
