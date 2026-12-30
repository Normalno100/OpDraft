package ru.opdraft.api.entity;

import com.fasterxml.jackson.databind.JsonNode;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.annotations.SQLDelete;
import org.hibernate.annotations.SQLRestriction;
import org.hibernate.type.SqlTypes;

import java.time.Instant;

/**
 * Событие аудит-журнала: кто (actor), что сделал (action), над какой
 * сущностью (entityType/entityId), состояния до и после мутации (jsonb)
 * и время события.
 */
@Entity
@Table(name = "audit_events")
@SQLDelete(sql = "UPDATE audit_events SET deleted_at = now(), updated_at = now() WHERE id = ?")
@SQLRestriction("deleted_at IS NULL")
public class AuditEvent extends AuditableEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "actor", nullable = false, length = 255)
    private String actor;

    @Column(name = "action", nullable = false, length = 64)
    private String action;

    @Column(name = "entity_type", nullable = false, length = 64)
    private String entityType;

    @Column(name = "entity_id")
    private Long entityId;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "before_json", columnDefinition = "jsonb")
    private JsonNode beforeJson;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "after_json", columnDefinition = "jsonb")
    private JsonNode afterJson;

    @Column(name = "occurred_at", nullable = false)
    private Instant timestamp;

    protected AuditEvent() {
    }

    public AuditEvent(String action, String entityType, Long entityId, String actor,
                      JsonNode beforeJson, JsonNode afterJson, Instant timestamp) {
        this.action = action;
        this.entityType = entityType;
        this.entityId = entityId;
        this.actor = actor;
        this.beforeJson = beforeJson;
        this.afterJson = afterJson;
        this.timestamp = timestamp;
    }

    public Long getId() {
        return id;
    }

    public String getActor() {
        return actor;
    }

    public String getAction() {
        return action;
    }

    public String getEntityType() {
        return entityType;
    }

    public Long getEntityId() {
        return entityId;
    }

    public JsonNode getBeforeJson() {
        return beforeJson;
    }

    public JsonNode getAfterJson() {
        return afterJson;
    }

    public Instant getTimestamp() {
        return timestamp;
    }
}
