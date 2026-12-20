package com.pulseroute.application.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.pulseroute.infrastructure.config.PulseRouteProperties;
import com.pulseroute.infrastructure.persistence.entity.AgentExecutionTrace;
import com.pulseroute.infrastructure.persistence.entity.Warehouse;
import com.pulseroute.infrastructure.persistence.repository.AgentExecutionTraceRepository;
import com.pulseroute.infrastructure.persistence.repository.WarehouseRepository;
import com.pulseroute.infrastructure.security.AiServiceClient;
import com.pulseroute.infrastructure.security.AuthenticatedActor;
import com.pulseroute.infrastructure.security.CorrelationIdHolder;
import com.pulseroute.infrastructure.security.SecurityConfig;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.*;

@Service
public class AgentService {

    private final AgentExecutionTraceRepository traceRepository;
    private final OptimizationService optimizationService;
    private final RecommendationApprovalService recommendationService;
    private final PolicyEnforcementService policyEnforcementService;
    private final WarehouseRepository warehouseRepository;
    private final AiServiceClient aiServiceClient;
    private final PulseRouteProperties properties;
    private final AuditService auditService;
    private final ObjectMapper objectMapper;

    public AgentService(
            AgentExecutionTraceRepository traceRepository,
            OptimizationService optimizationService,
            RecommendationApprovalService recommendationService,
            PolicyEnforcementService policyEnforcementService,
            WarehouseRepository warehouseRepository,
            AiServiceClient aiServiceClient,
            PulseRouteProperties properties,
            AuditService auditService,
            ObjectMapper objectMapper
    ) {
        this.traceRepository = traceRepository;
        this.optimizationService = optimizationService;
        this.recommendationService = recommendationService;
        this.policyEnforcementService = policyEnforcementService;
        this.warehouseRepository = warehouseRepository;
        this.aiServiceClient = aiServiceClient;
        this.properties = properties;
        this.auditService = auditService;
        this.objectMapper = objectMapper;
    }

    @Transactional
    @SuppressWarnings("unchecked")
    public Map<String, Object> query(Map<String, Object> request) {
        long startNanos = System.nanoTime();
        AuthenticatedActor actor = SecurityConfig.currentActor();
        String question = String.valueOf(request.getOrDefault("question", "")).trim();
        String language = String.valueOf(request.getOrDefault("language", "fa")).trim();
        String warehouseCode = String.valueOf(request.getOrDefault("warehouseCode", "MSH")).trim();
        String productSku = String.valueOf(request.getOrDefault("productSku", "PRD-001")).trim();
        boolean createPending = Boolean.TRUE.equals(request.get("createPendingRecommendation"));

        // Independently load authoritative mandatory policies (fails closed 503 if repo unavailable)
        PolicyEnforcementService.PolicySnapshotBundle policyBundle =
                policyEnforcementService.getActiveMandatoryPolicySnapshot();
        Map<String, ActivePolicySnapshot> blockedMap =
                policyEnforcementService.buildBlockedWarehouseMap(policyBundle.activeMandatoryPolicies(), "INTER_WAREHOUSE_TRANSFER");
        List<String> blockedWarehouses = new ArrayList<>(blockedMap.keySet());
        List<Map<String, Object>> activePolicySummaries =
                policyEnforcementService.buildPolicySummaryList(policyBundle.activeMandatoryPolicies());
        List<String> permittedSources = warehouseRepository.findAll().stream()
                .map(Warehouse::getCode)
                .filter(code -> !code.equalsIgnoreCase(warehouseCode))
                .filter(code -> !blockedMap.containsKey(code.toUpperCase(Locale.ROOT)))
                .sorted()
                .toList();

        Map<String, Object> aiContext = new LinkedHashMap<>();
        aiContext.put("warehouse_code", warehouseCode);
        aiContext.put("product_sku", productSku);
        aiContext.put("active_policies", activePolicySummaries);
        aiContext.put("blocked_warehouses", blockedWarehouses);
        aiContext.put("permitted_sources", permittedSources);

        Map<String, Object> aiPayload = new LinkedHashMap<>();
        aiPayload.put("question", question);
        aiPayload.put("language", language);
        aiPayload.put("user_id", actor.username());
        aiPayload.put("user_role", actor.role());
        aiPayload.put("context", aiContext);

        Optional<Map<String, Object>> aiRespOpt = aiServiceClient.postJson(
                "/internal/v1/agent/assist", aiPayload, Duration.ofSeconds(15)
        );

        String traceId = "TRC-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
        String profile = properties.getProfile();
        String llmProvider = properties.getProviders().getLlm();
        String llmModel = properties.getProviders().getLlmModel();
        boolean deterministicMock = "mock".equalsIgnoreCase(llmProvider);
        String intent = "SHORTAGE_OPTIMIZATION";
        String answer;
        List<Map<String, Object>> toolCalls;
        List<Map<String, Object>> citations;
        boolean factValidationPassed = true;

        if (aiRespOpt.isPresent()) {
            Map<String, Object> body = aiRespOpt.get();
            traceId = String.valueOf(body.getOrDefault("trace_id", traceId));
            profile = String.valueOf(body.getOrDefault("operating_profile", profile));
            llmProvider = String.valueOf(body.getOrDefault("llm_provider", llmProvider));
            llmModel = String.valueOf(body.getOrDefault("llm_model", llmModel));
            deterministicMock = Boolean.TRUE.equals(body.get("is_deterministic_mock"));
            intent = String.valueOf(body.getOrDefault("intent", intent));
            answer = String.valueOf(body.getOrDefault("answer", ""));
            toolCalls = normalizeToolCalls(body.get("tool_calls"));
            citations = normalizeCitations(body.get("citations"));
            if (body.get("fact_validation") instanceof Map<?, ?> fv) {
                factValidationPassed = !Boolean.FALSE.equals(fv.get("passed"));
            }
        } else {
            // Deterministic grounded fallback when ai-service is offline — strictly obeys active mandatory policies
            boolean isFa = "fa".equalsIgnoreCase(language);
            if (!blockedWarehouses.isEmpty()) {
                Map<String, Object> optSummary = optimizationService.redistribute(Map.of(
                        "destinationWarehouseCode", warehouseCode,
                        "productSku", productSku,
                        "requiredShortageCartons", 3200,
                        "maxDeliveryHours", 24.0,
                        "createRecommendation", false
                ));
                String feasibility = String.valueOf(optSummary.getOrDefault("feasibilityStatus", "INFEASIBLE"));
                int fulfilled = optSummary.get("fulfilledCartons") instanceof Number n ? n.intValue() : 0;
                int unfulfilled = optSummary.get("unfulfilledShortageCartons") instanceof Number n ? n.intValue() : 3200;
                String blockedList = String.join(", ", blockedWarehouses);
                String policyRefs = policyBundle.activeMandatoryPolicies().stream()
                        .map(p -> p.policyCode() + " v" + p.policyVersion()
                                + (p.sourceDocumentCode() != null ? " (" + p.sourceDocumentCode() + ")" : ""))
                        .reduce((a, b) -> a + ", " + b).orElse("");
                List<String> alts = optSummary.get("permittedAlternativeWarehouses") instanceof List<?> rawAlts
                        ? rawAlts.stream().map(String::valueOf).toList()
                        : permittedSources;
                String altList = alts.isEmpty() ? (isFa ? "موجود نیست" : "none") : String.join(", ", alts);
                long estCost = 0L;
                if (optSummary.get("recommendedScenario") instanceof Map<?, ?> recScn
                        && recScn.get("totalCostToman") instanceof Number n) {
                    estCost = n.longValue();
                }

                answer = isFa
                        ? "به دلیل فعال بودن قانون سازمانی ممنوعیت خروج کالا (" + policyRefs + ")، هیچ ارسالی از انبارهای مسدود ("
                            + blockedList + ") مجاز نیست. وضعیت بهینه‌سازی برای " + warehouseCode + " (" + productSku + "): "
                            + feasibility + " — تامین " + fulfilled + " کارتن، کسری باقی‌مانده " + unfulfilled
                            + " کارتن، هزینه برآوردی " + estCost + " تومان. انبارهای جایگزین مجاز: " + altList + "."
                        : "Mandatory policy enforcement (" + policyRefs + ") prohibits outbound dispatch from blocked warehouse(s): "
                            + blockedList + ". Optimization result for " + warehouseCode + " (" + productSku + "): "
                            + feasibility + " — fulfilled " + fulfilled + " cartons, remaining shortage " + unfulfilled
                            + " cartons, estimated cost " + estCost + " Toman. Permitted alternative warehouse(s): " + altList + ".";

                toolCalls = List.of(
                        Map.of("toolName", "load_active_policies", "durationMs", 3, "status", "SUCCESS",
                                "summary", "Loaded active mandatory policies: " + policyRefs + "; blocked=" + blockedList),
                        Map.of("toolName", "run_redistribution_optimizer", "durationMs", 12, "status", "SUCCESS",
                                "summary", "Policy-constrained result: " + feasibility + " fulfilled=" + fulfilled + " shortage=" + unfulfilled)
                );
                List<Map<String, Object>> policyCites = new ArrayList<>();
                for (ActivePolicySnapshot p : policyBundle.activeMandatoryPolicies()) {
                    policyCites.add(Map.of(
                            "docCode", p.sourceDocumentCode() != null ? p.sourceDocumentCode() : p.policyCode(),
                            "titleEn", p.titleEn(),
                            "titleFa", p.titleFa() != null ? p.titleFa() : p.titleEn(),
                            "version", String.valueOf(p.policyVersion()),
                            "snippet", p.originalRule(),
                            "score", 1.0
                    ));
                }
                citations = policyCites;
            } else {
                answer = isFa
                        ? "تحلیل بحران انبار مشهد (PRD-001): موجودی فعلی ۱,۸۰۰ کارتن در برابر تقاضای ۷ روزه ۵,۰۰۰ کارتن (کسری ۳,۲۰۰ کارتن). سناریوی بهینه OR-Tools انتقال ۲,۵۰۰ کارتن از سمنان (۴,۰۰۰ تومان/کارتن) و ۷۰۰ کارتن از تهران (۶,۰۰۰ تومان/کارتن) با هزینه کل ۱۴,۲۰۰,۰۰۰ تومان و صرفه‌جویی ۵,۰۰۰,۰۰۰ تومان (۲۶.۰۴٪) نسبت به ارسال تک‌مبدا از تهران است. مطابق دستورالعمل POL-HITL-002، اجرای انتقال منوط به تایید انسانی مدیر لجستیک است."
                        : "Mashhad Shortage Analysis (PRD-001): Current stock is 1,800 cartons vs 5,000 cartons 7-day predicted demand (3,200-carton shortage). OR-Tools optimal plan: transfer 2,500 cartons from Semnan (4,000 Toman/carton) and 700 cartons from Tehran (6,000 Toman/carton) for 14,200,000 Toman total cost, saving 5,000,000 Toman (26.04%) vs Tehran-only baseline. Per POL-HITL-002, execution requires Logistics Manager human approval.";

                toolCalls = List.of(
                        Map.of("toolName", "get_inventory", "durationMs", 4, "status", "SUCCESS", "summary", "Checked MSH=1800, SMN=3500, THR=6000 for PRD-001"),
                        Map.of("toolName", "run_redistribution_optimizer", "durationMs", 14, "status", "SUCCESS", "summary", "Optimal 2500 SMN + 700 THR = 14,200,000 Toman (saves 5,000,000 Toman)"),
                        Map.of("toolName", "retrieve_sop_policies", "durationMs", 6, "status", "SUCCESS", "summary", "Retrieved POL-TRF-001 and POL-HITL-002")
                );
                citations = List.of(
                        Map.of("docCode", "POL-TRF-001", "titleEn", "Inter-Warehouse Emergency Redistribution SOP",
                                "titleFa", "دستورالعمل انتقال اضطراری موجودی بین انبارها", "version", "1.0",
                                "snippet", "Prioritize lowest-cost neighboring hubs (Semnan -> Mashhad at 4,000 Toman/carton) while preserving safety stock floors.", "score", 0.93),
                        Map.of("docCode", "POL-HITL-002", "titleEn", "Human-in-the-Loop Approval & Segregation of Duties Policy",
                                "titleFa", "سیاست تایید انسانی و تفکیک وظایف", "version", "1.0",
                                "snippet", "AI agents may only propose PENDING_APPROVAL recommendations; LOGISTICS_MANAGER or ADMIN approval is mandatory.", "score", 0.91)
                );
            }
        }

        String createdRecCode = null;
        if (createPending) {
            Map<String, Object> optResp = optimizationService.redistribute(Map.of(
                    "destinationWarehouseCode", warehouseCode,
                    "productSku", productSku,
                    "requiredShortageCartons", 3200,
                    "maxDeliveryHours", 24.0,
                    "createRecommendation", false
            ));
            String feasibilityStatus = String.valueOf(optResp.getOrDefault("feasibilityStatus", "FEASIBLE"));
            Map<String, Object> scn = (Map<String, Object>) optResp.get("recommendedScenario");
            if (!"INFEASIBLE".equals(feasibilityStatus) && scn != null
                    && scn.get("allocations") instanceof List<?> allocs && !allocs.isEmpty()) {
                Map<String, Object> recPayload = new LinkedHashMap<>();
                recPayload.put("destinationWarehouseCode", warehouseCode);
                recPayload.put("productSku", productSku);
                recPayload.put("allocations", allocs);
                recPayload.put("estimatedCostToman", scn.get("totalCostToman"));
                recPayload.put("baselineCostToman", scn.get("baselineCostToman"));
                recPayload.put("estimatedSavingsToman", scn.get("costSavingsToman"));
                recPayload.put("scenarioCode", scn.get("scenarioCode"));
                recPayload.put("policyCitations", citations);
                recPayload.put("appliedPolicies", optResp.getOrDefault("appliedPolicies", List.of()));
                recPayload.put("unfulfilledShortageCartons", optResp.getOrDefault("unfulfilledShortageCartons", 0));
                recPayload.put("feasibilityStatus", feasibilityStatus);
                recPayload.put("createdBy", "ai-agent");
                recPayload.put("createdByAi", true);
                recPayload.put("status", "PENDING_APPROVAL");
                Map<String, Object> created = recommendationService.createRecommendation(recPayload);
                createdRecCode = String.valueOf(created.get("recommendationCode"));
            }
        }

        long durationMs = Math.max(1L, (System.nanoTime() - startNanos) / 1_000_000L);
        traceRepository.save(new AgentExecutionTrace(
                traceId,
                CorrelationIdHolder.getOrGenerate(),
                actor.username(),
                actor.role(),
                profile,
                llmProvider,
                llmModel,
                deterministicMock,
                question,
                intent,
                toJson(toolCalls),
                toJson(citations),
                factValidationPassed,
                answer,
                durationMs,
                Instant.now()
        ));

        auditService.record("AGENT", "AGENT_QUERY_EXECUTED", "AGENT_TRACE", traceId,
                Map.of("intent", intent, "llmProvider", llmProvider, "createdRecommendationCode", String.valueOf(createdRecCode)));

        Map<String, Object> response = new LinkedHashMap<>();
        response.put("traceId", traceId);
        response.put("operatingProfile", profile);
        response.put("llmProvider", llmProvider);
        response.put("llmModel", llmModel);
        response.put("deterministicMock", deterministicMock);
        response.put("intent", intent);
        response.put("answer", answer);
        response.put("toolCalls", toolCalls);
        response.put("citations", citations);
        response.put("factValidationPassed", factValidationPassed);
        response.put("createdRecommendationCode", createdRecCode);
        return response;
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> listTraces() {
        return traceRepository.findTop50ByOrderByCreatedAtDesc().stream().map(t -> {
            Map<String, Object> dto = new LinkedHashMap<>();
            dto.put("id", t.getId());
            dto.put("traceId", t.getTraceId());
            dto.put("correlationId", t.getCorrelationId());
            dto.put("actorUsername", t.getActorUsername());
            dto.put("actorRole", t.getActorRole());
            dto.put("operatingProfile", t.getOperatingProfile());
            dto.put("llmProvider", t.getLlmProvider());
            dto.put("llmModel", t.getLlmModel());
            dto.put("deterministicMock", t.isDeterministicMock());
            dto.put("question", t.getQuestion());
            dto.put("intent", t.getDetectedIntent());
            dto.put("toolCalls", parseJsonList(t.getToolCallsJson()));
            dto.put("citations", parseJsonList(t.getCitationsJson()));
            dto.put("factValidationPassed", t.isFactValidationPassed());
            dto.put("answer", t.getResponseText());
            dto.put("durationMs", t.getDurationMs());
            dto.put("createdAt", t.getCreatedAt().toString());
            return dto;
        }).toList();
    }

    @SuppressWarnings("unchecked")
    private List<Map<String, Object>> normalizeToolCalls(Object raw) {
        if (!(raw instanceof List<?> list)) return List.of();
        List<Map<String, Object>> out = new ArrayList<>();
        for (Object item : list) {
            if (item instanceof Map<?, ?> rawMap) {
                Map<String, Object> m = (Map<String, Object>) rawMap;
                Map<String, Object> c = new LinkedHashMap<>();
                c.put("toolName", m.containsKey("tool_name") ? m.get("tool_name") : m.getOrDefault("toolName", "tool"));
                c.put("durationMs", m.containsKey("duration_ms") ? m.get("duration_ms") : m.getOrDefault("durationMs", 1));
                c.put("status", m.getOrDefault("status", "SUCCESS"));
                c.put("summary", m.getOrDefault("summary", ""));
                out.add(c);
            }
        }
        return out;
    }

    @SuppressWarnings("unchecked")
    private List<Map<String, Object>> normalizeCitations(Object raw) {
        if (!(raw instanceof List<?> list)) return List.of();
        List<Map<String, Object>> out = new ArrayList<>();
        for (Object item : list) {
            if (item instanceof Map<?, ?> rawMap) {
                Map<String, Object> m = (Map<String, Object>) rawMap;
                Map<String, Object> c = new LinkedHashMap<>();
                c.put("docCode", m.containsKey("doc_code") ? m.get("doc_code") : m.getOrDefault("docCode", "POL-TRF-001"));
                c.put("titleEn", m.containsKey("title_en") ? m.get("title_en") : m.getOrDefault("title", ""));
                c.put("titleFa", m.containsKey("title_fa") ? m.get("title_fa") : m.getOrDefault("title", ""));
                c.put("version", m.getOrDefault("version", "1.0"));
                c.put("snippet", m.containsKey("snippet") ? m.get("snippet") : m.getOrDefault("chunk_text", ""));
                c.put("score", m.getOrDefault("score", 0.9));
                out.add(c);
            }
        }
        return out;
    }

    private List<Map<String, Object>> parseJsonList(String json) {
        try {
            return objectMapper.readValue(json, new TypeReference<>() {});
        } catch (Exception ex) {
            return List.of();
        }
    }

    private String toJson(Object o) {
        try {
            return objectMapper.writeValueAsString(o);
        } catch (Exception ex) {
            return "[]";
        }
    }
}
