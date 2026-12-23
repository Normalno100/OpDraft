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
import org.hibernate.annotations.SQLDelete;
import org.hibernate.annotations.SQLRestriction;

import java.math.BigDecimal;

@Entity
@Table(name = "bays")
@SQLDelete(sql = "UPDATE bays SET deleted_at = now(), updated_at = now() WHERE id = ?")
@SQLRestriction("deleted_at IS NULL")
public class Bay extends AuditableEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "substation_id", nullable = false)
    private Substation substation;

    @Column(name = "name", nullable = false, length = 255)
    private String name;

    @Column(name = "voltage_kv", precision = 6, scale = 1)
    private BigDecimal voltageKv;

    protected Bay() {
    }

    public Bay(Substation substation, String name) {
        this.substation = substation;
        this.name = name;
    }

    public Bay(Substation substation, String name, BigDecimal voltageKv) {
        this.substation = substation;
        this.name = name;
        this.voltageKv = voltageKv;
    }

    public Long getId() {
        return id;
    }

    public Substation getSubstation() {
        return substation;
    }

    public void setSubstation(Substation substation) {
        this.substation = substation;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public BigDecimal getVoltageKv() {
        return voltageKv;
    }

    public void setVoltageKv(BigDecimal voltageKv) {
        this.voltageKv = voltageKv;
    }
}
