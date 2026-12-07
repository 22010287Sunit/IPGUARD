package com.ipguard.domain.patent;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "jurisdiction")
public class Jurisdiction {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "jurisdiction_id", nullable = false)
    private Long jurisdictionId;
    @Column(name = "code", nullable = false, length = 20)
    private String code;
    @Column(name = "name", nullable = false, length = 150)
    private String name;
    @Column(name = "active", nullable = false)
    private boolean active;
    protected Jurisdiction() { }
    public Long getJurisdictionId() { return jurisdictionId; }
    public String getCode() { return code; }
    public String getName() { return name; }
    public boolean isActive() { return active; }
}
