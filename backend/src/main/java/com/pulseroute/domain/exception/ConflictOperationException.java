package com.pulseroute.domain.exception;

public class ConflictOperationException extends DomainException {
    public ConflictOperationException(String code, String message) {
        super(code, message);
    }
}
