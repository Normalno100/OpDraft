package ru.opdraft.api.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.annotations.SQLDelete;
import org.hibernate.annotations.SQLRestriction;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "devices")
@SQLDelete(sql = "UPDATE devices SET deleted_at = now(), updated_at = now() WHERE id = ?")
@SQLRestriction("deleted_at IS NULL")
public class Device extends AuditableEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "bay_id", nullable = false)
    private Bay bay;

    @Column(name = "name", nullable = false, length = 255)
    private String name;

    @Column(name = "type", nullable = false, length = 64)
    private String type;

    @Column(name = "state", nullable = false, length = 64)
    private String state = "UNKNOWN";

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "control_places", nullable = false, columnDefinition = "jsonb")
    private String controlPlaces = "[]";

    protected Device() {
    }

    public Device(Bay bay, String name, String type) {
        this.bay = bay;
        this.name = name;
        this.type = type;
    }

    public Long getId() {
        return id;
    }

    public Bay getBay() {
        return bay;
    }

    public void setBay(Bay bay) {
        this.bay = bay;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getType() {
        return type;
    }

    public void setType(String type) {
        this.type = type;
    }

    public String getState() {
        return state;
    }

    public void setState(String state) {
        this.state = state;
    }

    public String getControlPlaces() {
        return controlPlaces;
    }

    public void setControlPlaces(String controlPlaces) {
        this.controlPlaces = controlPlaces;
    }
}
