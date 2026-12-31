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

/** Запись истории проверок верификатора для бланка переключений. */
@Entity
@Table(name = "blank_verification_history")
@SQLDelete(sql = "UPDATE blank_verification_history SET deleted_at = now(), updated_at = now() WHERE id = ?")
@SQLRestriction("deleted_at IS NULL")
public class BlankVerificationHistoryEntity extends AuditableEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "blank_id", nullable = false)
    private Long blankId;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "report_json", nullable = false, columnDefinition = "jsonb")
    private JsonNode reportJson;

    @Column(name = "verified_by", nullable = false, length = 255)
    private String verifiedBy;

    @Column(name = "verified_at", nullable = false)
    private Instant verifiedAt;

    protected BlankVerificationHistoryEntity() {
    }

    public BlankVerificationHistoryEntity(Long blankId, JsonNode reportJson,
                                          String verifiedBy, Instant verifiedAt) {
        this.blankId = blankId;
        this.reportJson = reportJson;
        this.verifiedBy = verifiedBy;
        this.verifiedAt = verifiedAt;
    }

    public Long getId() {
        return id;
    }

    public Long getBlankId() {
        return blankId;
    }

    public JsonNode getReportJson() {
        return reportJson;
    }

    public String getVerifiedBy() {
        return verifiedBy;
    }

    public Instant getVerifiedAt() {
        return verifiedAt;
    }
}
