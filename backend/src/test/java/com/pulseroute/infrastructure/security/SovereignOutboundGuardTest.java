package com.pulseroute.infrastructure.security;

import com.pulseroute.domain.exception.SovereignNetworkException;
import com.pulseroute.infrastructure.config.PulseRouteProperties;
import org.junit.jupiter.api.Test;

import java.net.URI;

import static org.junit.jupiter.api.Assertions.*;

class SovereignOutboundGuardTest {

    @Test
    void blocksExternalUrlsWhenOfflinePolicyEnabled() {
        PulseRouteProperties props = new PulseRouteProperties();
        props.setAllowExternalNetwork(false);
        SovereignOutboundGuard guard = new SovereignOutboundGuard(props);

        assertThrows(SovereignNetworkException.class,
                () -> guard.assertUriAllowed(URI.create("https://api.openai.com/v1/chat/completions")));
        assertThrows(SovereignNetworkException.class,
                () -> guard.assertUriAllowed(URI.create("https://tile.openstreetmap.org/1/1/1.png")));
        assertThrows(SovereignNetworkException.class,
                () -> guard.assertProviderNetworkPolicy("openai-compatible", true));
    }

    @Test
    void allowsLocalhostAndInternalSovereignHosts() {
        PulseRouteProperties props = new PulseRouteProperties();
        props.setAllowExternalNetwork(false);
        SovereignOutboundGuard guard = new SovereignOutboundGuard(props);

        assertDoesNotThrow(() -> guard.assertUriAllowed(URI.create("http://127.0.0.1:8000/health")));
        assertDoesNotThrow(() -> guard.assertUriAllowed(URI.create("http://localhost:11434/api/generate")));
        assertDoesNotThrow(() -> guard.assertUriAllowed(URI.create("http://ai-service:8000/internal/v1/agent/assist")));
        assertDoesNotThrow(() -> guard.assertProviderNetworkPolicy("ollama", false));
    }

    @Test
    void allowsExternalUrlsWhenExplicitlyEnabled() {
        PulseRouteProperties props = new PulseRouteProperties();
        props.setAllowExternalNetwork(true);
        SovereignOutboundGuard guard = new SovereignOutboundGuard(props);

        assertDoesNotThrow(() -> guard.assertUriAllowed(URI.create("https://api.openai.com/v1/models")));
        assertDoesNotThrow(() -> guard.assertProviderNetworkPolicy("openai-compatible", true));
    }
}
