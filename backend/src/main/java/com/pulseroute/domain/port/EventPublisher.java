package com.pulseroute.domain.port;

import java.time.Instant;
import java.util.Map;

public interface EventPublisher {
    record DomainEvent(String eventId, String eventType, String correlationId, Instant occurredAt, Map<String, Object> payload) {}

    void publish(DomainEvent event);
    ProviderCapability capability();
}
