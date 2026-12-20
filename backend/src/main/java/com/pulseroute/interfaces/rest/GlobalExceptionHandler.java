package com.pulseroute.interfaces.rest;

import com.pulseroute.domain.exception.*;
import com.pulseroute.infrastructure.security.CorrelationIdHolder;
import jakarta.persistence.OptimisticLockException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@RestControllerAdvice
public class GlobalExceptionHandler {

    @ExceptionHandler(EntityNotFoundException.class)
    public ResponseEntity<Map<String, Object>> handleNotFound(EntityNotFoundException ex) {
        return build(HttpStatus.NOT_FOUND, ex.getErrorCode(), ex.getMessage());
    }

    @ExceptionHandler(ForbiddenOperationException.class)
    public ResponseEntity<Map<String, Object>> handleForbidden(ForbiddenOperationException ex) {
        return build(HttpStatus.FORBIDDEN, ex.getErrorCode(), ex.getMessage());
    }

    @ExceptionHandler(SovereignNetworkException.class)
    public ResponseEntity<Map<String, Object>> handleSovereignNetwork(SovereignNetworkException ex) {
        return build(HttpStatus.FORBIDDEN, ex.getErrorCode(), ex.getMessage());
    }

    @ExceptionHandler(PolicyViolationException.class)
    public ResponseEntity<Map<String, Object>> handlePolicyViolation(PolicyViolationException ex) {
        String corrId = CorrelationIdHolder.getOrGenerate();
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("code", ex.getErrorCode());
        body.put("warehouseCode", ex.getWarehouseCode());
        body.put("policyId", ex.getPolicyId());
        body.put("policyVersion", ex.getPolicyVersion());
        body.put("sourceDocumentCode", ex.getSourceDocumentCode());
        body.put("message", ex.getMessage());
        body.put("messageFa", ex.getMessageFa());
        body.put("correlationId", corrId);
        body.put("timestamp", Instant.now().toString());
        body.put("details", List.of(ex.getMessage()));

        HttpHeaders headers = new HttpHeaders();
        headers.set(CorrelationIdHolder.HEADER_NAME, corrId);
        return ResponseEntity.status(HttpStatus.UNPROCESSABLE_ENTITY).headers(headers).body(body);
    }

    @ExceptionHandler(PolicyConflictException.class)
    public ResponseEntity<Map<String, Object>> handlePolicyConflict(PolicyConflictException ex) {
        String corrId = CorrelationIdHolder.getOrGenerate();
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("code", ex.getErrorCode());
        body.put("message", ex.getMessage());
        body.put("conflicts", ex.getConflicts());
        body.put("correlationId", corrId);
        body.put("timestamp", Instant.now().toString());
        body.put("details", List.of(ex.getMessage()));

        HttpHeaders headers = new HttpHeaders();
        headers.set(CorrelationIdHolder.HEADER_NAME, corrId);
        return ResponseEntity.status(HttpStatus.CONFLICT).headers(headers).body(body);
    }

    @ExceptionHandler(PolicyRepositoryUnavailableException.class)
    public ResponseEntity<Map<String, Object>> handlePolicyUnavailable(PolicyRepositoryUnavailableException ex) {
        return build(HttpStatus.SERVICE_UNAVAILABLE, ex.getErrorCode(), ex.getMessage());
    }

    @ExceptionHandler({
            ConflictOperationException.class,
            InvalidStateTransitionException.class,
            OptimisticLockException.class,
            ObjectOptimisticLockingFailureException.class
    })
    public ResponseEntity<Map<String, Object>> handleConflict(Exception ex) {
        String code = (ex instanceof DomainException de) ? de.getErrorCode() : "CONFLICT";
        return build(HttpStatus.CONFLICT, code, ex.getMessage());
    }

    @ExceptionHandler({DomainInvariantException.class, IllegalArgumentException.class, MethodArgumentNotValidException.class})
    public ResponseEntity<Map<String, Object>> handleBadRequest(Exception ex) {
        String code = (ex instanceof DomainException de) ? de.getErrorCode() : "BAD_REQUEST";
        return build(HttpStatus.BAD_REQUEST, code, ex.getMessage());
    }

    @ExceptionHandler(RateLimitExceededException.class)
    public ResponseEntity<Map<String, Object>> handleRateLimit(RateLimitExceededException ex) {
        return build(HttpStatus.TOO_MANY_REQUESTS, ex.getErrorCode(), ex.getMessage());
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<Map<String, Object>> handleUnexpected(Exception ex) {
        return build(HttpStatus.INTERNAL_SERVER_ERROR, "INTERNAL_SERVER_ERROR", ex.getMessage());
    }

    private ResponseEntity<Map<String, Object>> build(HttpStatus status, String code, String message) {
        String corrId = CorrelationIdHolder.getOrGenerate();
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("code", code);
        body.put("message", message != null ? message : status.getReasonPhrase());
        body.put("correlationId", corrId);
        body.put("timestamp", Instant.now().toString());
        body.put("details", List.of(message != null ? message : status.getReasonPhrase()));

        HttpHeaders headers = new HttpHeaders();
        headers.set(CorrelationIdHolder.HEADER_NAME, corrId);
        return ResponseEntity.status(status).headers(headers).body(body);
    }
}
