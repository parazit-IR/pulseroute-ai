package com.pulseroute.application.service;

import com.pulseroute.domain.exception.ForbiddenOperationException;
import com.pulseroute.domain.model.UserRole;
import com.pulseroute.infrastructure.config.PulseRouteProperties;
import com.pulseroute.infrastructure.security.AiServiceClient;
import com.pulseroute.infrastructure.security.AuthenticatedActor;
import com.pulseroute.infrastructure.security.SecurityConfig;
import com.pulseroute.infrastructure.security.SovereignOutboundGuard;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.*;

@Service
public class ProviderManagementService {

    private final PulseRouteProperties properties;
    private final SovereignOutboundGuard outboundGuard;
    private final AiServiceClient aiServiceClient;
    private final AuditService auditService;

    public ProviderManagementService(
            PulseRouteProperties properties,
            SovereignOutboundGuard outboundGuard,
            AiServiceClient aiServiceClient,
            AuditService auditService
    ) {
        this.properties = properties;
        this.outboundGuard = outboundGuard;
        this.aiServiceClient = aiServiceClient;
        this.auditService = auditService;
    }

    public Map<String, Object> getProvidersStatus() {
        PulseRouteProperties.Providers p = properties.getProviders();
        boolean aiHealthy = aiServiceClient.getJson("/health", Duration.ofSeconds(2)).isPresent();

        List<Map<String, Object>> providers = List.of(
                providerEntry("LlmProvider", p.getLlm(), true, "mock".equalsIgnoreCase(p.getLlm()),
                        "openai-compatible".equalsIgnoreCase(p.getLlm()),
                        List.of("mock", "ollama", "openai-compatible"),
                        Map.of("model", p.getLlmModel(), "aiServiceReachable", aiHealthy)),
                providerEntry("ForecastProvider", p.getForecast(), true, false, false,
                        List.of("lightgbm", "seasonal-baseline"),
                        Map.of("modelVersion", "lgbm-v1.0")),
                providerEntry("AnomalyDetectionProvider", p.getAnomaly(), true, false, false,
                        List.of("isolation-forest", "zscore-baseline"),
                        Map.of()),
                providerEntry("OptimizationProvider", p.getOptimization(), true, false, false,
                        List.of("ortools", "greedy-baseline"),
                        Map.of("solver", "CP-SAT/LP")),
                providerEntry("EmbeddingProvider", p.getEmbedding(), true, "deterministic-test".equalsIgnoreCase(p.getEmbedding()), false,
                        List.of("local", "deterministic-test"),
                        Map.of("dimensions", 256)),
                providerEntry("VectorStoreProvider", p.getVectorStore(), true, false, false,
                        List.of("pgvector", "in-memory"),
                        Map.of()),
                providerEntry("MapProvider", p.getMap(), true, false, false,
                        List.of("offline", "osm"),
                        Map.of("offlineGeoJson", true)),
                providerEntry("DataProvider", p.getData(), true, false, false,
                        List.of("synthetic", "csv", "postgres"),
                        Map.of())
        );

        Map<String, Object> resp = new LinkedHashMap<>();
        resp.put("operatingProfile", properties.getProfile());
        resp.put("allowExternalNetwork", outboundGuard.isAllowExternalNetwork());
        resp.put("outboundAllowlist", outboundGuard.getAllowlist());
        resp.put("providers", providers);
        return resp;
    }

    public Map<String, Object> switchProviders(Map<String, Object> payload) {
        AuthenticatedActor actor = SecurityConfig.currentActor();
        if (!UserRole.fromString(actor.role()).canSwitchProviders()) {
            auditService.recordIsolated("SECURITY", "PROVIDER_SWITCH_FORBIDDEN", "PROVIDERS", "RUNTIME",
                    Map.of("actor", actor.username(), "role", actor.role()));
            throw new ForbiddenOperationException("FORBIDDEN_PROVIDER_SWITCH",
                    "Only ADMIN role may switch operating profile or AI providers");
        }

        PulseRouteProperties.Providers p = properties.getProviders();
        if (payload.get("llmProvider") instanceof String llm && !llm.isBlank()) {
            boolean needsExternal = "openai-compatible".equalsIgnoreCase(llm.trim());
            outboundGuard.assertProviderNetworkPolicy(llm.trim(), needsExternal);
            p.setLlm(llm.trim());
        }
        if (payload.get("operatingProfile") instanceof String prof && !prof.isBlank()) {
            properties.setProfile(prof.trim().toUpperCase(Locale.ROOT));
        }
        if (payload.get("llmModel") instanceof String model && !model.isBlank()) {
            p.setLlmModel(model.trim());
        }
        if (payload.get("forecastProvider") instanceof String fp && !fp.isBlank()) {
            p.setForecast(fp.trim());
        }
        if (payload.get("optimizationProvider") instanceof String op && !op.isBlank()) {
            p.setOptimization(op.trim());
        }
        if (payload.get("embeddingProvider") instanceof String ep && !ep.isBlank()) {
            p.setEmbedding(ep.trim());
        }
        if (payload.get("vectorStoreProvider") instanceof String vp && !vp.isBlank()) {
            p.setVectorStore(vp.trim());
        }

        // Best-effort sync with local ai-service
        aiServiceClient.postJson("/internal/v1/providers/switch", Map.of(
                "operating_profile", properties.getProfile(),
                "llm_provider", p.getLlm(),
                "llm_model", p.getLlmModel(),
                "forecast_provider", p.getForecast(),
                "optimization_provider", p.getOptimization()
        ), Duration.ofSeconds(3));

        auditService.record("PROVIDERS", "PROVIDERS_SWITCHED", "PROVIDERS", properties.getProfile(),
                Map.of("llmProvider", p.getLlm(), "llmModel", p.getLlmModel(),
                        "forecastProvider", p.getForecast(), "optimizationProvider", p.getOptimization()));

        return getProvidersStatus();
    }

    private Map<String, Object> providerEntry(String port, String activeId, boolean healthy,
                                              boolean deterministicMock, boolean externalRequired,
                                              List<String> options, Map<String, Object> metadata) {
        Map<String, Object> entry = new LinkedHashMap<>();
        entry.put("port", port);
        entry.put("activeProviderId", activeId);
        entry.put("healthy", healthy);
        entry.put("deterministicMock", deterministicMock);
        entry.put("externalNetworkRequired", externalRequired);
        entry.put("availableOptions", options);
        entry.put("metadata", metadata);
        return entry;
    }
}
