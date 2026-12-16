package com.ipguard.product.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.LinkedHashMap;
import java.util.Map;

/** Persists authorization denials independently so the denial survives the request rollback. */
@Component
public class AuthorizationDenialAudit {
    private final JdbcTemplate jdbc;
    private final ObjectMapper objectMapper;

    public AuthorizationDenialAudit(JdbcTemplate jdbc, ObjectMapper objectMapper) {
        this.jdbc = jdbc;
        this.objectMapper = objectMapper;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void write(Long actorUserId, String actorEmail, String permission,
                      String scopeType, String resourceType, Long resourceId) {
        Map<String, Object> details = new LinkedHashMap<>();
        details.put("actorUserId", actorUserId);
        details.put("actorEmail", actorEmail);
        details.put("requiredPermission", permission);
        details.put("requestedScope", scopeType);
        details.put("resourceType", resourceType);
        details.put("resourceId", resourceId);
        try {
            jdbc.update("INSERT INTO audit_event " +
                            "(actor_user_id,entity_type,entity_id,action,occurred_at,after_json,reason) " +
                            "VALUES (?,'AUTHORIZATION',?,'AUTHORIZATION_DENIED',UTC_TIMESTAMP(6),CAST(? AS JSON),'Required live database permission was not present.')",
                    actorUserId, resourceId == null ? 0L : resourceId, objectMapper.writeValueAsString(details));
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("Could not serialize authorization denial audit.", exception);
        }
    }

    /** Logs a protected resource denial in its own transaction, including missing IDs. */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void writeAccessDenied(Long actorUserId, String actorEmail, String entityType,
                                  long entityId, String reason) {
        Map<String, Object> details = new LinkedHashMap<>();
        details.put("actorUserId", actorUserId);
        details.put("actorEmail", actorEmail);
        details.put("reason", reason);
        try {
            jdbc.update("INSERT INTO audit_event " +
                            "(actor_user_id,entity_type,entity_id,action,occurred_at,after_json,reason) " +
                            "VALUES (?,?,?,'ACCESS_DENIED',UTC_TIMESTAMP(6),CAST(? AS JSON),?)",
                    actorUserId, entityType, entityId, objectMapper.writeValueAsString(details), reason);
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("Could not serialize access denial audit.", exception);
        }
    }
}
