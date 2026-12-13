package com.pulseroute.domain.exception;

public class InvalidStateTransitionException extends DomainException {
    public InvalidStateTransitionException(String fromState, String toState) {
        super("INVALID_STATE_TRANSITION",
                "Invalid recommendation lifecycle transition from " + fromState + " to " + toState);
    }
}
