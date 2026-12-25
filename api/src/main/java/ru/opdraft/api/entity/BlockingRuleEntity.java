package ru.opdraft.api.entity;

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

/**
 * Строка таблицы {@code blocking_rules}: правило блокировки как данные.
 * Формат {@code predicateJson} описан в {@code docs/blocking-rules.md}.
 */
@Entity
@Table(name = "blocking_rules")
@SQLDelete(sql = "UPDATE blocking_rules SET deleted_at = now(), updated_at = now() WHERE id = ?")
@SQLRestriction("deleted_at IS NULL")
public class BlockingRuleEntity extends AuditableEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "code", nullable = false, unique = true, length = 64)
    private String code;

    @Column(name = "description", nullable = false, columnDefinition = "text")
    private String description;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "predicate_json", nullable = false, columnDefinition = "jsonb")
    private String predicateJson;

    @Column(name = "severity", nullable = false, length = 16)
    private String severity;

    @Column(name = "normative_ref", nullable = false, length = 512)
    private String normativeRef;

    @Column(name = "enabled", nullable = false)
    private boolean enabled = true;

    protected BlockingRuleEntity() {
    }

    public BlockingRuleEntity(String code, String description, String predicateJson,
                              String severity, String normativeRef) {
        this.code = code;
        this.description = description;
        this.predicateJson = predicateJson;
        this.severity = severity;
        this.normativeRef = normativeRef;
        this.enabled = true;
    }

    public Long getId() {
        return id;
    }

    public String getCode() {
        return code;
    }

    public void setCode(String code) {
        this.code = code;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public String getPredicateJson() {
        return predicateJson;
    }

    public void setPredicateJson(String predicateJson) {
        this.predicateJson = predicateJson;
    }

    public String getSeverity() {
        return severity;
    }

    public void setSeverity(String severity) {
        this.severity = severity;
    }

    public String getNormativeRef() {
        return normativeRef;
    }

    public void setNormativeRef(String normativeRef) {
        this.normativeRef = normativeRef;
    }

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }
}
