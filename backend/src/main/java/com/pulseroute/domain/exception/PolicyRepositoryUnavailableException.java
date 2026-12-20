package com.pulseroute.domain.exception;

public class PolicyRepositoryUnavailableException extends DomainException {

    public PolicyRepositoryUnavailableException(String message) {
        super("POLICY_REPOSITORY_UNAVAILABLE", message);
    }

    public PolicyRepositoryUnavailableException(String message, Throwable cause) {
        super("POLICY_REPOSITORY_UNAVAILABLE", message);
        initCause(cause);
    }
}
