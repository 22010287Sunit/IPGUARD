package com.ipguard.domain.protection;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

@Entity
@Table(name = "protection_type", uniqueConstraints =
        @UniqueConstraint(name = "uq_protection_type_code", columnNames = "code"))
public class ProtectionType {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "protection_type_id", nullable = false)
    private Long protectionTypeId;

    @Column(name = "code", nullable = false, length = 50)
    private String code;

    @Column(name = "label", nullable = false, length = 120)
    private String label;

    @Column(name = "mechanism_class", nullable = false, length = 30)
    private String mechanismClass;

    @Column(name = "description", nullable = false, length = 500)
    private String description;

    @Column(name = "active", nullable = false)
    private boolean active;

    protected ProtectionType() { }

    public Long getProtectionTypeId() { return protectionTypeId; }
    public String getCode() { return code; }
    public String getLabel() { return label; }
    public String getMechanismClass() { return mechanismClass; }
    public String getDescription() { return description; }
    public boolean isActive() { return active; }
}
