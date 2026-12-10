package com.ipguard.product.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

@Component
public class AuditEventWriter {
    private final JdbcTemplate jdbc;
    private final ObjectMapper objectMapper;

    public AuditEventWriter(JdbcTemplate jdbc, ObjectMapper objectMapper) {
        this.jdbc = jdbc;
        this.objectMapper = objectMapper;
    }

    /** Called only from a transactional service method; failures propagate and roll back its business write. */
    public void write(long actorUserId, String entityType, long entityId, String action,
                      Object before, Object after) {
        writeWithActor(actorUserId, entityType, entityId, action, before, after);
    }

    /** Writes a system-originated event without an actor, in the caller's transaction. */
    public void writeSystem(String entityType, long entityId, String action, Object before, Object after) {
        writeWithActor(null, entityType, entityId, action, before, after);
    }

    private void writeWithActor(Long actorUserId, String entityType, long entityId, String action,
                                Object before, Object after) {
        jdbc.update("INSERT INTO audit_event " +
                        "(actor_user_id,entity_type,entity_id,action,occurred_at,before_json,after_json) " +
                        "VALUES (?,?,?,?,UTC_TIMESTAMP(6),CAST(? AS JSON),CAST(? AS JSON))",
                actorUserId, entityType, entityId, action, json(before), json(after));
    }

    private String json(Object value) {
        if (value == null) return null;
        try {
            return objectMapper.writeValueAsString(value);
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("Could not serialize audit event.", exception);
        }
    }
}
