package com.pulseroute.domain.port;

import java.util.Map;

public interface MapProvider {
    Map<String, Object> loadOfflineNetworkGeoJson();
    ProviderCapability capability();
}
