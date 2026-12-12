package com.pulseroute.domain.port;

import java.util.Map;

public record ProviderCapability(
    String providerId,
    String category,
    boolean deterministicMock,
    boolean externalNetworkRequired,
    boolean healthy,
    Map<String, Object> metadata
) {}
