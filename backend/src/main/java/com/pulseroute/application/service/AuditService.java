package com.pulseroute.application.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.pulseroute.infrastructure.persistence.entity.AuditLog;
import com.pulseroute.infrastructure.persistence.repository.AuditLogRepository;
import com.pulseroute.infrastructure.security.AuthenticatedActor;
import com.pulseroute.infrastructure.security.CorrelationIdHolder;
import com.pulseroute.infrastructure.security.SecurityConfig;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
public class AuditService {

    private final AuditLogRepository auditLogRepository;
    private final ObjectMapper objectMapper;

    public AuditService(AuditLogRepository auditLogRepository, ObjectMapper objectMapper) {
        this.auditLogRepository = auditLogRepository;
        this.objectMapper = objectMapper;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public AuditLog recordIsolated(String eventCategory, String action, String entityType, String entityId, Object details) {
        return saveLog(SecurityConfig.currentActor(), eventCategory, action, entityType, entityId, details);
    }

    @Transactional
    public AuditLog record(String eventCategory, String action, String entityType, String entityId, Object details) {
        return saveLog(SecurityConfig.currentActor(), eventCategory, action, entityType, entityId, details);
    }

    @Transactional
    public AuditLog recordAs(AuthenticatedActor actor, String eventCategory, String action, String entityType, String entityId, Object details) {
        return saveLog(actor != null ? actor : AuthenticatedActor.systemActor(), eventCategory, action, entityType, entityId, details);
    }

    private AuditLog saveLog(AuthenticatedActor actor, String eventCategory, String action,
                             String entityType, String entityId, Object details) {
        String json;
        try {
            json = details instanceof String s ? s : objectMapper.writeValueAsString(details != null ? details : Map.of());
        } catch (Exception ex) {
            json = "{\"raw\":\"" + String.valueOf(details).replace("\"", "'") + "\"}";
        }
        AuditLog log = new AuditLog(
                CorrelationIdHolder.getOrGenerate(),
                actor.username(),
                actor.role(),
                eventCategory,
                action,
                entityType,
                entityId,
                json,
                Instant.now()
        );
        return auditLogRepository.save(log);
    }

    @Transactional(readOnly = true)
    public Map<String, Object> listPaged(String category, int page, int size) {
        int safePage = Math.max(0, page);
        int safeSize = Math.min(200, Math.max(1, size));
        Page<AuditLog> result = (category != null && !category.isBlank())
                ? auditLogRepository.findByEventCategoryOrderByCreatedAtDesc(category.trim().toUpperCase(), PageRequest.of(safePage, safeSize))
                : auditLogRepository.findAllByOrderByCreatedAtDesc(PageRequest.of(safePage, safeSize));

        List<Map<String, Object>> items = result.getContent().stream().map(this::toDto).toList();
        Map<String, Object> resp = new LinkedHashMap<>();
        resp.put("items", items);
        resp.put("total", result.getTotalElements());
        resp.put("page", safePage);
        resp.put("size", safeSize);
        return resp;
    }

    public Map<String, Object> toDto(AuditLog log) {
        Map<String, Object> dto = new LinkedHashMap<>();
        dto.put("id", log.getId());
        dto.put("correlationId", log.getCorrelationId());
        dto.put("actorUsername", log.getActorUsername());
        dto.put("actorRole", log.getActorRole());
        dto.put("eventCategory", log.getEventCategory());
        dto.put("action", log.getAction());
        dto.put("entityType", log.getEntityType());
        dto.put("entityId", log.getEntityId());
        dto.put("detailsJson", log.getDetailsJson());
        dto.put("createdAt", log.getCreatedAt().toString());
        return dto;
    }
}
