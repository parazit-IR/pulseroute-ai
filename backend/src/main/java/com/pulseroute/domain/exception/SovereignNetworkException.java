package com.pulseroute.domain.exception;

public class SovereignNetworkException extends DomainException {
    public SovereignNetworkException(String message) {
        super("SOVEREIGN_NETWORK_POLICY_VIOLATION", message);
    }
}
