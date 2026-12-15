package com.pulseroute.infrastructure.persistence.repository;

import com.pulseroute.infrastructure.persistence.entity.SimulationState;
import org.springframework.data.jpa.repository.JpaRepository;

public interface SimulationStateRepository extends JpaRepository<SimulationState, Integer> {
}
