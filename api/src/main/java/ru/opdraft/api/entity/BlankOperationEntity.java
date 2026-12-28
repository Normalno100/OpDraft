package ru.opdraft.api.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.SQLDelete;
import org.hibernate.annotations.SQLRestriction;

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

    protected BlankOperationEntity() {
    }

    public BlankOperationEntity(Long blankId, int sequenceNo, String operationId, String type,
                                String targetDeviceId, String groundingId, String controlPlace,
                                String source, String note) {
        this.blankId = blankId;
        this.sequenceNo = sequenceNo;
        this.operationId = operationId;
        this.type = type;
        this.targetDeviceId = targetDeviceId;
        this.groundingId = groundingId;
        this.controlPlace = controlPlace;
        this.source = source;
        this.note = note;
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

    public String getSource() {
        return source;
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
