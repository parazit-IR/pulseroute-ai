package com.pulseroute.infrastructure.persistence.repository;

import com.pulseroute.infrastructure.persistence.entity.Shipment;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface ShipmentRepository extends JpaRepository<Shipment, Long> {
    Optional<Shipment> findByShipmentCode(String shipmentCode);
    List<Shipment> findAllByOrderByDispatchedAtDesc();
    List<Shipment> findByAnomalyFlaggedTrueOrderByDispatchedAtDesc();
    List<Shipment> findBySourceWarehouseCodeOrDestinationWarehouseCodeOrderByDispatchedAtDesc(
            String sourceWarehouseCode, String destinationWarehouseCode
    );
}
