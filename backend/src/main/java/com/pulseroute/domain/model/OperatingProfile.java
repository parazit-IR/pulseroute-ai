package com.pulseroute.domain.model;

public enum OperatingProfile {
    DEMO("DEMO"),
    LOCAL_AI("LOCAL-AI"),
    TEST("TEST");

    private final String wireValue;

    OperatingProfile(String wireValue) {
        this.wireValue = wireValue;
    }

    public String wireValue() {
        return wireValue;
    }

    public static OperatingProfile fromWireValue(String raw) {
        if (raw == null || raw.isBlank()) {
            return DEMO;
        }
        String normalized = raw.trim().toUpperCase();
        return switch (normalized) {
            case "DEMO" -> DEMO;
            case "LOCAL-AI", "LOCAL_AI" -> LOCAL_AI;
            case "TEST" -> TEST;
            default -> throw new IllegalArgumentException("Unsupported operating profile: " + raw);
        };
    }
}
