package com.pulseroute.domain.port;

import java.util.List;

public interface DocumentProvider {
    record PolicyDocument(String docCode, String titleEn, String titleFa, String category,
                          String language, String version, String allowedRoles, boolean synthetic, String content) {}

    List<PolicyDocument> loadDocuments();
    ProviderCapability capability();
}
