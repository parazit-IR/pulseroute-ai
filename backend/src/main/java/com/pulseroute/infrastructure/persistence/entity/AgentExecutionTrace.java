package com.pulseroute.infrastructure.persistence.entity;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "agent_execution_traces")
public class AgentExecutionTrace {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "trace_id", length = 64, nullable = false, unique = true)
    private String traceId;

    @Column(name = "correlation_id", length = 64, nullable = false)
    private String correlationId;

    @Column(name = "actor_username", length = 64, nullable = false)
    private String actorUsername;

    @Column(name = "actor_role", length = 40, nullable = false)
    private String actorRole;

    @Column(name = "operating_profile", length = 24, nullable = false)
    private String operatingProfile;

    @Column(name = "llm_provider", length = 32, nullable = false)
    private String llmProvider;

    @Column(name = "llm_model", length = 64, nullable = false)
    private String llmModel;

    @Column(name = "is_deterministic_mock", nullable = false)
    private boolean deterministicMock;

    @Column(name = "question", columnDefinition = "TEXT", nullable = false)
    private String question;

    @Column(name = "detected_intent", length = 64, nullable = false)
    private String detectedIntent;

    @Column(name = "tool_calls_json", columnDefinition = "TEXT", nullable = false)
    private String toolCallsJson;

    @Column(name = "citations_json", columnDefinition = "TEXT", nullable = false)
    private String citationsJson;

    @Column(name = "fact_validation_passed", nullable = false)
    private boolean factValidationPassed;

    @Column(name = "response_text", columnDefinition = "TEXT", nullable = false)
    private String responseText;

    @Column(name = "duration_ms", nullable = false)
    private long durationMs;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt = Instant.now();

    public AgentExecutionTrace() {
    }

    public AgentExecutionTrace(String traceId, String correlationId, String actorUsername,
                               String actorRole, String operatingProfile, String llmProvider,
                               String llmModel, boolean deterministicMock, String question,
                               String detectedIntent, String toolCallsJson, String citationsJson,
                               boolean factValidationPassed, String responseText,
                               long durationMs, Instant createdAt) {
        this.traceId = traceId;
        this.correlationId = correlationId;
        this.actorUsername = actorUsername;
        this.actorRole = actorRole;
        this.operatingProfile = operatingProfile;
        this.llmProvider = llmProvider;
        this.llmModel = llmModel;
        this.deterministicMock = deterministicMock;
        this.question = question;
        this.detectedIntent = detectedIntent;
        this.toolCallsJson = toolCallsJson;
        this.citationsJson = citationsJson;
        this.factValidationPassed = factValidationPassed;
        this.responseText = responseText;
        this.durationMs = durationMs;
        this.createdAt = createdAt;
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getTraceId() { return traceId; }
    public void setTraceId(String traceId) { this.traceId = traceId; }
    public String getCorrelationId() { return correlationId; }
    public void setCorrelationId(String correlationId) { this.correlationId = correlationId; }
    public String getActorUsername() { return actorUsername; }
    public void setActorUsername(String actorUsername) { this.actorUsername = actorUsername; }
    public String getActorRole() { return actorRole; }
    public void setActorRole(String actorRole) { this.actorRole = actorRole; }
    public String getOperatingProfile() { return operatingProfile; }
    public void setOperatingProfile(String operatingProfile) { this.operatingProfile = operatingProfile; }
    public String getLlmProvider() { return llmProvider; }
    public void setLlmProvider(String llmProvider) { this.llmProvider = llmProvider; }
    public String getLlmModel() { return llmModel; }
    public void setLlmModel(String llmModel) { this.llmModel = llmModel; }
    public boolean isDeterministicMock() { return deterministicMock; }
    public void setDeterministicMock(boolean deterministicMock) { this.deterministicMock = deterministicMock; }
    public String getQuestion() { return question; }
    public void setQuestion(String question) { this.question = question; }
    public String getDetectedIntent() { return detectedIntent; }
    public void setDetectedIntent(String detectedIntent) { this.detectedIntent = detectedIntent; }
    public String getToolCallsJson() { return toolCallsJson; }
    public void setToolCallsJson(String toolCallsJson) { this.toolCallsJson = toolCallsJson; }
    public String getCitationsJson() { return citationsJson; }
    public void setCitationsJson(String citationsJson) { this.citationsJson = citationsJson; }
    public boolean isFactValidationPassed() { return factValidationPassed; }
    public void setFactValidationPassed(boolean factValidationPassed) { this.factValidationPassed = factValidationPassed; }
    public String getResponseText() { return responseText; }
    public void setResponseText(String responseText) { this.responseText = responseText; }
    public long getDurationMs() { return durationMs; }
    public void setDurationMs(long durationMs) { this.durationMs = durationMs; }
    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
}
