package ru.opdraft.api.entity;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.fasterxml.jackson.databind.node.ObjectNode;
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

/** Операция бланка переключений с авторством и отметкой исполнения. */
@Entity
@Table(name = "blank_operations")
@SQLDelete(sql = "UPDATE blank_operations SET deleted_at = now(), updated_at = now() WHERE id = ?")
@SQLRestriction("deleted_at IS NULL")
public class BlankOperationEntity extends AuditableEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "blank_id", nullable = false)
    private Long blankId;

    @Column(name = "sequence_no", nullable = false)
    private int sequenceNo;

    @Column(name = "operation_id", nullable = false, length = 64)
    private String operationId;

    @Column(name = "type", nullable = false, length = 64)
    private String type;

    @Column(name = "target_device_id", nullable = false, length = 255)
    private String targetDeviceId;

    @Column(name = "grounding_id", length = 255)
    private String groundingId;

    @Column(name = "control_place", length = 16)
    private String controlPlace;

    @Column(name = "group_name", length = 255)
    private String groupName;

    @Column(name = "target_state", length = 16)
    private String targetState;

    @Column(name = "source", nullable = false, length = 16)
    private String source;

    @Column(name = "note", length = 2000)
    private String note;

    @Column(name = "executed", nullable = false)
    private boolean executed;

    @Column(name = "executed_at")
    private Instant executedAt;

    @Column(name = "executed_by", length = 255)
    private String executedBy;

    @Column(name = "execution_comment", length = 1000)
    private String executionComment;

    /**
     * Операция в формате jsonb по контракту {@code Operation}
     * (id, type, targetDeviceId, groundingId, controlPlace).
     * Синхронизирована с реляционными колонками при создании записи.
     */
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "operation_json", columnDefinition = "jsonb", nullable = false)
    private JsonNode operationJson;

    protected BlankOperationEntity() {
    }

    public BlankOperationEntity(Long blankId, int sequenceNo, String operationId, String type,
                                String targetDeviceId, String groundingId, String controlPlace,
                                String source, String note) {
        this(blankId, sequenceNo, operationId, type, targetDeviceId, groundingId, controlPlace,
                source, note, null, null);
    }

    public BlankOperationEntity(Long blankId, int sequenceNo, String operationId, String type,
                                String targetDeviceId, String groundingId, String controlPlace,
                                String source, String note, String groupName, String targetState) {
        this.blankId = blankId;
        this.sequenceNo = sequenceNo;
        this.operationId = operationId;
        this.type = type;
        this.targetDeviceId = targetDeviceId;
        this.groundingId = groundingId;
        this.controlPlace = controlPlace;
        this.groupName = groupName;
        this.targetState = targetState;
        this.source = source;
        this.note = note;
        this.operationJson = buildOperationJson(operationId, type, targetDeviceId,
                groundingId, controlPlace);
    }

    private static JsonNode buildOperationJson(String operationId, String type,
                                               String targetDeviceId, String groundingId,
                                               String controlPlace) {
        ObjectNode node = JsonNodeFactory.instance.objectNode();
        node.put("id", operationId);
        node.put("type", type);
        node.put("targetDeviceId", targetDeviceId);
        if (groundingId == null) {
            node.putNull("groundingId");
        } else {
            node.put("groundingId", groundingId);
        }
        if (controlPlace == null) {
            node.putNull("controlPlace");
        } else {
            node.put("controlPlace", controlPlace);
        }
        return node;
    }

    public Long getId() {
        return id;
    }

    public Long getBlankId() {
        return blankId;
    }

    public int getSequenceNo() {
        return sequenceNo;
    }

    public String getOperationId() {
        return operationId;
    }

    public String getType() {
        return type;
    }

    public String getTargetDeviceId() {
        return targetDeviceId;
    }

    public String getGroundingId() {
        return groundingId;
    }

    public String getControlPlace() {
        return controlPlace;
    }

    public String getGroupName() {
        return groupName;
    }

    public String getTargetState() {
        return targetState;
    }

    public String getSource() {
        return source;
    }

    public JsonNode getOperationJson() {
        return operationJson;
    }

    public String getNote() {
        return note;
    }

    public boolean isExecuted() {
        return executed;
    }

    public void setExecuted(boolean executed) {
        this.executed = executed;
    }

    public Instant getExecutedAt() {
        return executedAt;
    }

    public void setExecutedAt(Instant executedAt) {
        this.executedAt = executedAt;
    }

    public String getExecutedBy() {
        return executedBy;
    }

    public void setExecutedBy(String executedBy) {
        this.executedBy = executedBy;
    }

    public String getExecutionComment() {
        return executionComment;
    }

    public void setExecutionComment(String executionComment) {
        this.executionComment = executionComment;
    }
}
