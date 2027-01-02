package ru.opdraft.api.entity;

import com.fasterxml.jackson.databind.JsonNode;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.annotations.SQLDelete;
import org.hibernate.annotations.SQLRestriction;
import org.hibernate.type.SqlTypes;
import ru.opdraft.api.service.BlankLifecycleService;
import ru.opdraft.core.model.BlankStatus;

import java.time.Instant;

/** Бланк переключений и его текущее состояние в конечном автомате. */
@Entity
@Table(name = "blanks")
@SQLDelete(sql = "UPDATE blanks SET deleted_at = now(), updated_at = now() WHERE id = ?")
@SQLRestriction("deleted_at IS NULL")
public class BlankEntity extends AuditableEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "task_id", nullable = false)
    private Long taskId;

    @Column(name = "substation_id", nullable = false)
    private Long substationId;

    @Column(name = "status", nullable = false, length = 32)
    private String status;

    @Column(name = "requires_manual_edit", nullable = false)
    private boolean requiresManualEdit = true;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "verification_report_json", columnDefinition = "jsonb")
    private JsonNode verificationReportJson;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "guardrail_result_json", columnDefinition = "jsonb")
    private JsonNode guardrailResultJson;

    @Column(name = "signature", length = 8192)
    private String signature;

    @Column(name = "approved_by", length = 255)
    private String approvedBy;

    @Column(name = "approved_at")
    private Instant approvedAt;

    @Column(name = "rejection_reason", columnDefinition = "text")
    private String rejectionReason;

    @Column(name = "submitted_at")
    private Instant submittedAt;

    @Column(name = "completed_at")
    private Instant completedAt;

    /** Версия для оптимистичной блокировки; инкрементируется Hibernate при каждом изменении. */
    @Version
    @Column(name = "version", nullable = false)
    private long version;

    protected BlankEntity() {
    }

    public BlankEntity(Long taskId, Long substationId, String status) {
        this.taskId = taskId;
        this.substationId = substationId;
        this.status = status;
    }

    public Long getId() {
        return id;
    }

    public Long getTaskId() {
        return taskId;
    }

    public void setTaskId(Long taskId) {
        this.taskId = taskId;
    }

    public Long getSubstationId() {
        return substationId;
    }

    public void setSubstationId(Long substationId) {
        this.substationId = substationId;
    }

    public String getStatus() {
        return status;
    }

    /**
     * Единственная точка мутации статуса сущности. Публичного сеттера нет:
     * авторизацию перехода и запись в аудит выполняет
     * {@link BlankLifecycleService}, который передаёт свой capability-токен.
     */
    public void applyLifecycleTransition(BlankStatus newStatus,
                                         BlankLifecycleService.TransitionAuthorization authorization) {
        if (authorization == null) {
            throw new IllegalStateException(
                    "Прямое изменение статуса бланка запрещено: переход только через BlankLifecycleService");
        }
        if (newStatus == null) {
            throw new IllegalArgumentException("Новый статус бланка не может быть null");
        }
        this.status = newStatus.name();
    }

    public boolean isRequiresManualEdit() {
        return requiresManualEdit;
    }

    public void setRequiresManualEdit(boolean requiresManualEdit) {
        this.requiresManualEdit = requiresManualEdit;
    }

    public JsonNode getVerificationReportJson() {
        return verificationReportJson;
    }

    public void setVerificationReportJson(JsonNode verificationReportJson) {
        this.verificationReportJson = verificationReportJson;
    }

    public JsonNode getGuardrailResultJson() {
        return guardrailResultJson;
    }

    public void setGuardrailResultJson(JsonNode guardrailResultJson) {
        this.guardrailResultJson = guardrailResultJson;
    }

    public String getSignature() {
        return signature;
    }

    public void setSignature(String signature) {
        this.signature = signature;
    }

    public String getApprovedBy() {
        return approvedBy;
    }

    public void setApprovedBy(String approvedBy) {
        this.approvedBy = approvedBy;
    }

    public Instant getApprovedAt() {
        return approvedAt;
    }

    public void setApprovedAt(Instant approvedAt) {
        this.approvedAt = approvedAt;
    }

    public String getRejectionReason() {
        return rejectionReason;
    }

    public void setRejectionReason(String rejectionReason) {
        this.rejectionReason = rejectionReason;
    }

    public Instant getSubmittedAt() {
        return submittedAt;
    }

    public void setSubmittedAt(Instant submittedAt) {
        this.submittedAt = submittedAt;
    }

    public Instant getCompletedAt() {
        return completedAt;
    }

    public void setCompletedAt(Instant completedAt) {
        this.completedAt = completedAt;
    }

    public long getVersion() {
        return version;
    }
}
