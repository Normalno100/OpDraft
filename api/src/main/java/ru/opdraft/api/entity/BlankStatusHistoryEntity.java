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

/** Запись журнала переходов статуса бланка переключений. */
@Entity
@Table(name = "blank_status_history")
@SQLDelete(sql = "UPDATE blank_status_history SET deleted_at = now(), updated_at = now() WHERE id = ?")
@SQLRestriction("deleted_at IS NULL")
public class BlankStatusHistoryEntity extends AuditableEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "blank_id", nullable = false)
    private Long blankId;

    @Column(name = "from_status", length = 32)
    private String fromStatus;

    @Column(name = "to_status", nullable = false, length = 32)
    private String toStatus;

    @Column(name = "transition", nullable = false, length = 64)
    private String transition;

    @Column(name = "comment", columnDefinition = "text")
    private String comment;

    @Column(name = "changed_by", nullable = false, length = 255)
    private String changedBy;

    @Column(name = "changed_at", nullable = false)
    private Instant changedAt;

    protected BlankStatusHistoryEntity() {
    }

    public BlankStatusHistoryEntity(Long blankId, String fromStatus, String toStatus,
                                    String transition, String comment,
                                    String changedBy, Instant changedAt) {
        this.blankId = blankId;
        this.fromStatus = fromStatus;
        this.toStatus = toStatus;
        this.transition = transition;
        this.comment = comment;
        this.changedBy = changedBy;
        this.changedAt = changedAt;
    }

    public Long getId() {
        return id;
    }

    public Long getBlankId() {
        return blankId;
    }

    public String getFromStatus() {
        return fromStatus;
    }

    public String getToStatus() {
        return toStatus;
    }

    public String getTransition() {
        return transition;
    }

    public String getComment() {
        return comment;
    }

    public String getChangedBy() {
        return changedBy;
    }

    public Instant getChangedAt() {
        return changedAt;
    }
}
