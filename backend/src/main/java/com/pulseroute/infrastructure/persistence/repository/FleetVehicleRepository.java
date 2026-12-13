package com.pulseroute.infrastructure.persistence.repository;

import com.pulseroute.infrastructure.persistence.entity.FleetVehicle;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface FleetVehicleRepository extends JpaRepository<FleetVehicle, Long> {
    Optional<FleetVehicle> findByVehicleCode(String vehicleCode);
    List<FleetVehicle> findByCurrentWarehouseCode(String currentWarehouseCode);
}
