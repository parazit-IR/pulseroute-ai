package com.pulseroute.domain.exception;

public class DomainInvariantException extends DomainException {
    public DomainInvariantException(String message) {
        super("DOMAIN_INVARIANT_VIOLATION", message);
    }

    public DomainInvariantException(String code, String message) {
        super(code, message);
    }
}
