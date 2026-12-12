package com.pulseroute.domain.port;

import java.util.List;

public interface VectorStoreProvider {
    record VectorChunk(String docCode, int chunkIndex, String docVersion, String language, String allowedRoles, String text, float[] embedding) {}
    record ScoredChunk(String docCode, int chunkIndex, String docVersion, String language, String text, double similarityScore) {}

    int upsertChunks(String docCode, List<VectorChunk> chunks);
    List<ScoredChunk> search(float[] queryEmbedding, String userRole, int topK);
    ProviderCapability capability();
}
