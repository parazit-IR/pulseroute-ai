package com.pulseroute.infrastructure.persistence.repository;

import com.pulseroute.infrastructure.persistence.entity.OptimizationScenario;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface OptimizationScenarioRepository extends JpaRepository<OptimizationScenario, Long> {
    Optional<OptimizationScenario> findByScenarioCode(String scenarioCode);
    List<OptimizationScenario> findAllByOrderByCreatedAtDesc();
}
