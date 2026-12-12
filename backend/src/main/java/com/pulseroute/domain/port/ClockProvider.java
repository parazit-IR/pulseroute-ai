package com.pulseroute.domain.port;

import java.time.Instant;

public interface ClockProvider {
    Instant now();
    Instant advanceSeconds(long seconds);
    void resetTo(Instant instant);
    ProviderCapability capability();
}
