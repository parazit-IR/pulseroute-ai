package com.pulseroute.infrastructure.security;

import com.pulseroute.domain.exception.SovereignNetworkException;
import com.pulseroute.infrastructure.config.PulseRouteProperties;
import org.springframework.stereotype.Component;

import java.net.URI;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;

@Component
public class SovereignOutboundGuard {

    private final PulseRouteProperties properties;

    public SovereignOutboundGuard(PulseRouteProperties properties) {
        this.properties = properties;
    }

    public boolean isAllowExternalNetwork() {
        return properties.isAllowExternalNetwork();
    }

    public List<String> getAllowlist() {
        return List.copyOf(properties.getOutboundAllowlist());
    }

    public void assertUriAllowed(URI uri) {
        if (uri == null) {
            throw new SovereignNetworkException("Outbound target URI cannot be null");
        }
        if (properties.isAllowExternalNetwork()) {
            return;
        }
        String host = uri.getHost();
        if (host == null || host.isBlank()) {
            throw new SovereignNetworkException("Outbound URI missing host: " + uri);
        }
        Set<String> allowed = properties.getOutboundAllowlist().stream()
                .filter(s -> s != null && !s.isBlank())
                .map(s -> s.trim().toLowerCase(Locale.ROOT))
                .collect(Collectors.toSet());
        String normalizedHost = host.trim().toLowerCase(Locale.ROOT);
        if (!allowed.contains(normalizedHost)) {
            throw new SovereignNetworkException(
                    "Outbound network access to '" + host + "' is blocked by sovereign offline policy (allow-external-network=false)"
            );
        }
    }

    public void assertProviderNetworkPolicy(String providerId, boolean externalNetworkRequired) {
        if (externalNetworkRequired && !properties.isAllowExternalNetwork()) {
            throw new SovereignNetworkException(
                    "Provider '" + providerId + "' requires external network access, which is disabled by sovereign policy"
            );
        }
    }
}
