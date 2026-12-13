package com.pulseroute.infrastructure.security;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.pulseroute.infrastructure.config.PulseRouteProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.net.ProxySelector;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Map;
import java.util.Optional;

/**
 * Sovereign HTTP client for local ai-service calls.
 * Always enforces ProxySelector.of(null) (direct NO_PROXY bypassing host HTTP_PROXY=127.0.0.1:8118)
 * and checks SovereignOutboundGuard before every outbound request.
 */
@Component
public class AiServiceClient {

    private static final Logger log = LoggerFactory.getLogger(AiServiceClient.class);

    private final PulseRouteProperties properties;
    private final SovereignOutboundGuard outboundGuard;
    private final ObjectMapper objectMapper;
    private final HttpClient httpClient;

    public AiServiceClient(
            PulseRouteProperties properties,
            SovereignOutboundGuard outboundGuard,
            ObjectMapper objectMapper
    ) {
        this.properties = properties;
        this.outboundGuard = outboundGuard;
        this.objectMapper = objectMapper;
        this.httpClient = HttpClient.newBuilder()
                .proxy(ProxySelector.of(null))
                .connectTimeout(Duration.ofSeconds(2))
                .build();
    }

    public HttpClient getDirectNoProxyHttpClient() {
        return httpClient;
    }

    public Optional<Map<String, Object>> postJson(String path, Object requestPayload, Duration timeout) {
        URI uri = buildUri(path);
        outboundGuard.assertUriAllowed(uri);
        try {
            String body = objectMapper.writeValueAsString(requestPayload);
            HttpRequest request = HttpRequest.newBuilder()
                    .uri(uri)
                    .timeout(timeout != null ? timeout : Duration.ofSeconds(8))
                    .header("Content-Type", "application/json")
                    .header("Accept", "application/json")
                    .header(CorrelationIdHolder.HEADER_NAME, CorrelationIdHolder.getOrGenerate())
                    .POST(HttpRequest.BodyPublishers.ofString(body, StandardCharsets.UTF_8))
                    .build();
            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            if (response.statusCode() >= 200 && response.statusCode() < 300) {
                Map<String, Object> parsed = objectMapper.readValue(response.body(), new TypeReference<>() {});
                return Optional.of(parsed);
            }
            log.debug("ai-service returned non-2xx status {} for {}", response.statusCode(), uri);
            return Optional.empty();
        } catch (Exception ex) {
            log.debug("ai-service unavailable at {} ({}); adapter fallback will be used", uri, ex.getMessage());
            return Optional.empty();
        }
    }

    public Optional<Map<String, Object>> getJson(String path, Duration timeout) {
        URI uri = buildUri(path);
        outboundGuard.assertUriAllowed(uri);
        try {
            HttpRequest request = HttpRequest.newBuilder()
                    .uri(uri)
                    .timeout(timeout != null ? timeout : Duration.ofSeconds(3))
                    .header("Accept", "application/json")
                    .header(CorrelationIdHolder.HEADER_NAME, CorrelationIdHolder.getOrGenerate())
                    .GET()
                    .build();
            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            if (response.statusCode() >= 200 && response.statusCode() < 300) {
                return Optional.of(objectMapper.readValue(response.body(), new TypeReference<>() {}));
            }
            return Optional.empty();
        } catch (Exception ex) {
            return Optional.empty();
        }
    }

    public Optional<Map<String, Object>> getExternalAllowedJson(URI uri, Duration timeout) {
        outboundGuard.assertUriAllowed(uri);
        try {
            HttpRequest request = HttpRequest.newBuilder()
                    .uri(uri)
                    .timeout(timeout != null ? timeout : Duration.ofSeconds(4))
                    .header("Accept", "application/json")
                    .header(CorrelationIdHolder.HEADER_NAME, CorrelationIdHolder.getOrGenerate())
                    .GET()
                    .build();
            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            if (response.statusCode() >= 200 && response.statusCode() < 300) {
                return Optional.of(objectMapper.readValue(response.body(), new TypeReference<>() {}));
            }
            return Optional.empty();
        } catch (Exception ex) {
            return Optional.empty();
        }
    }

    private URI buildUri(String path) {
        String base = properties.getAiServiceUrl();
        if (base.endsWith("/")) {
            base = base.substring(0, base.length() - 1);
        }
        String normalizedPath = path.startsWith("/") ? path : "/" + path;
        return URI.create(base + normalizedPath);
    }
}
