package com.ipguard.domain.patent;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "standard_status_code")
public class StandardStatusCode {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "standard_status_code_id", nullable = false)
    private Long standardStatusCodeId;
    @Column(name = "code", nullable = false, length = 40)
    private String code;
    @Column(name = "label", nullable = false, length = 100)
    private String label;
    @Column(name = "description", nullable = false, length = 500)
    private String description;
    @Column(name = "active", nullable = false)
    private boolean active;
    protected StandardStatusCode() { }
    public Long getStandardStatusCodeId() { return standardStatusCodeId; }
    public String getCode() { return code; }
    public String getLabel() { return label; }
    public boolean isActive() { return active; }
}
