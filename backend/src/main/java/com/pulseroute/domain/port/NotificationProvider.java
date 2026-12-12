package com.pulseroute.domain.port;

public interface NotificationProvider {
    void notifyAlert(String alertCode, String severity, String titleEn, String titleFa);
    ProviderCapability capability();
}
