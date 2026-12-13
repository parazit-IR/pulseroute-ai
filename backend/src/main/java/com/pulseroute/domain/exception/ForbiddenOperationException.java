package com.pulseroute.domain.exception;

public class ForbiddenOperationException extends DomainException {
    public ForbiddenOperationException(String code, String message) {
        super(code, message);
    }
}
