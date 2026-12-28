package ru.opdraft.api.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.SQLDelete;
import org.hibernate.annotations.SQLRestriction;

/** Задача на переключение, созданная оператором (POST /tasks). */
@Entity
@Table(name = "tasks")
@SQLDelete(sql = "UPDATE tasks SET deleted_at = now(), updated_at = now() WHERE id = ?")
@SQLRestriction("deleted_at IS NULL")
public class TaskEntity extends AuditableEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "substation_id", nullable = false)
    private Long substationId;

    @Column(name = "text", nullable = false, columnDefinition = "text")
    private String text;

    @Column(name = "blank_id")
    private Long blankId;

    protected TaskEntity() {
    }

    public TaskEntity(Long substationId, String text) {
        this.substationId = substationId;
        this.text = text;
    }

    public Long getId() {
        return id;
    }

    public Long getSubstationId() {
        return substationId;
    }

    public void setSubstationId(Long substationId) {
        this.substationId = substationId;
    }

    public String getText() {
        return text;
    }

    public void setText(String text) {
        this.text = text;
    }

    public Long getBlankId() {
        return blankId;
    }

    public void setBlankId(Long blankId) {
        this.blankId = blankId;
    }
}
