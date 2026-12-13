package com.pulseroute.domain.exception;

public class EntityNotFoundException extends DomainException {
    public EntityNotFoundException(String entityType, String identifier) {
        super("RESOURCE_NOT_FOUND", entityType + " not found: " + identifier);
    }
}
