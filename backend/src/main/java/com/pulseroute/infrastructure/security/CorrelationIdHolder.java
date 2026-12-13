package com.pulseroute.infrastructure.security;

import org.slf4j.MDC;

import java.util.UUID;

public final class CorrelationIdHolder {

    public static final String HEADER_NAME = "X-Correlation-ID";
    public static final String MDC_KEY = "correlationId";
    private static final ThreadLocal<String> CURRENT = new ThreadLocal<>();

    private CorrelationIdHolder() {
    }

    public static String getOrGenerate() {
        String existing = CURRENT.get();
        if (existing != null && !existing.isBlank()) {
            return existing;
        }
        String mdc = MDC.get(MDC_KEY);
        if (mdc != null && !mdc.isBlank()) {
            CURRENT.set(mdc);
            return mdc;
        }
        String generated = "corr-" + UUID.randomUUID().toString().substring(0, 12);
        set(generated);
        return generated;
    }

    public static void set(String correlationId) {
        String sanitized = (correlationId == null || correlationId.isBlank())
                ? "corr-" + UUID.randomUUID().toString().substring(0, 12)
                : correlationId.trim();
        if (sanitized.length() > 64) {
            sanitized = sanitized.substring(0, 64);
        }
        CURRENT.set(sanitized);
        MDC.put(MDC_KEY, sanitized);
    }

    public static void clear() {
        CURRENT.remove();
        MDC.remove(MDC_KEY);
    }
}
