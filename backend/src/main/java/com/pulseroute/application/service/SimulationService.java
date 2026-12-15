package com.pulseroute.application.service;

import com.pulseroute.domain.exception.DomainInvariantException;
import com.pulseroute.domain.exception.ForbiddenOperationException;
import com.pulseroute.domain.model.UserRole;
import com.pulseroute.infrastructure.persistence.entity.SimulationState;
import com.pulseroute.infrastructure.persistence.repository.SimulationStateRepository;
import com.pulseroute.infrastructure.security.AuthenticatedActor;
import com.pulseroute.infrastructure.security.SecurityConfig;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

@Service
public class SimulationService {

    private final SimulationStateRepository simulationStateRepository;
    private final DataSeederService dataSeederService;
    private final AuditService auditService;

    public SimulationService(
            SimulationStateRepository simulationStateRepository,
            DataSeederService dataSeederService,
            AuditService auditService
    ) {
        this.simulationStateRepository = simulationStateRepository;
        this.dataSeederService = dataSeederService;
        this.auditService = auditService;
    }

    @Transactional(readOnly = true)
    public Map<String, Object> getStatus() {
        SimulationState state = simulationStateRepository.findById(1)
                .orElseGet(() -> new SimulationState(1, "default", 42, DataSeederService.DEFAULT_SIMULATED_TIME,
                        false, 1.0, "MASHHAD_SHORTAGE", 0, Instant.now()));
        return toDto(state);
    }

    @Transactional
    public Map<String, Object> control(Map<String, Object> payload) {
        AuthenticatedActor actor = SecurityConfig.currentActor();
        if (!UserRole.fromString(actor.role()).canControlSimulation()) {
            auditService.recordIsolated("SECURITY", "SIMULATION_CONTROL_FORBIDDEN", "SIMULATION", "1",
                    Map.of("actor", actor.username(), "role", actor.role()));
            throw new ForbiddenOperationException("FORBIDDEN_SIMULATION_CONTROL",
                    "Role " + actor.role() + " is not allowed to control simulation");
        }

        String action = String.valueOf(payload.getOrDefault("action", "")).trim().toUpperCase(Locale.ROOT);
        int hours = payload.get("hours") instanceof Number n ? n.intValue() : 24;
        int seed = payload.get("seed") instanceof Number n ? n.intValue() : 42;

        SimulationState state = simulationStateRepository.findById(1)
                .orElseGet(() -> simulationStateRepository.save(
                        new SimulationState(1, "default", seed, DataSeederService.DEFAULT_SIMULATED_TIME,
                                false, 1.0, "MASHHAD_SHORTAGE", 0, Instant.now())
                ));

        Instant now = Instant.now();
        switch (action) {
            case "START" -> state.setRunning(true);
            case "PAUSE" -> state.setRunning(false);
            case "ADVANCE_HOURS" -> {
                state.setSimulatedTime(state.getSimulatedTime().plus(Math.max(1, hours), ChronoUnit.HOURS));
                state.setTickCount(state.getTickCount() + 1);
            }
            case "TRIGGER_MASHHAD_CRISIS", "REPLAY_INCIDENT" -> {
                dataSeederService.triggerMashhadCrisis();
                state.setActiveCrisis("MASHHAD_SHORTAGE");
                state.setTickCount(state.getTickCount() + 1);
            }
            case "RESET", "RESEED" -> {
                dataSeederService.resetAndReseed(seed);
                state = simulationStateRepository.findById(1).orElse(state);
            }
            default -> throw new DomainInvariantException("Unsupported simulation action: " + action);
        }

        state.setUpdatedAt(now);
        SimulationState saved = simulationStateRepository.save(state);
        auditService.record("SIMULATION", "SIMULATION_" + action, "SIMULATION", "1",
                Map.of("hours", hours, "seed", seed, "activeCrisis", String.valueOf(saved.getActiveCrisis())));
        return toDto(saved);
    }

    private Map<String, Object> toDto(SimulationState s) {
        Map<String, Object> dto = new LinkedHashMap<>();
        dto.put("demoProfile", s.getDemoProfile());
        dto.put("randomSeed", s.getRandomSeed());
        dto.put("simulatedTime", s.getSimulatedTime().toString());
        dto.put("running", s.isRunning());
        dto.put("speedMultiplier", s.getSpeedMultiplier());
        dto.put("activeCrisis", s.getActiveCrisis());
        dto.put("tickCount", s.getTickCount());
        return dto;
    }
}
