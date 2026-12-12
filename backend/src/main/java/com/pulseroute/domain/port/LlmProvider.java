package com.pulseroute.domain.port;

import java.util.List;
import java.util.Map;

public interface LlmProvider {
    record LlmRequest(String systemPrompt, String userPrompt, double temperature, int maxTokens) {}
    record LlmResponse(String content, String model, String providerId, boolean deterministicMock, long latencyMs) {}

    LlmResponse generate(LlmRequest request);
    ProviderCapability capability();
}
