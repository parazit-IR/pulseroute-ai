package com.pulseroute.domain.port;

import java.util.List;

public interface EmbeddingProvider {
    int dimension();
    List<float[]> embedAll(List<String> texts);
    ProviderCapability capability();
}
