package com.ipguard.domain.protection;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.Instant;

@Entity
@Table(name = "protection_record", indexes = {
        @Index(name = "ix_protection_record_jurisdiction_type", columnList = "jurisdiction_id,protection_type_id"),
        @Index(name = "ix_protection_record_external_identifier", columnList = "external_identifier")
})
public class ProtectionRecord {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "protection_record_id", nullable = false)
    private Long protectionRecordId;

    @Column(name = "jurisdiction_id", nullable = false)
    private Long jurisdictionId;

    @Column(name = "protection_type_id", nullable = false)
    private Long protectionTypeId;

    @Column(name = "external_identifier", length = 200)
    private String externalIdentifier;

    @Column(name = "title", length = 500)
    private String title;

    @Column(name = "authority", length = 200)
    private String authority;

    @Column(name = "archived", nullable = false)
    private boolean archived;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false, columnDefinition = "timestamp(6)")
    private Instant createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false, columnDefinition = "timestamp(6)")
    private Instant updatedAt;

    protected ProtectionRecord() { }

    public ProtectionRecord(Long jurisdictionId, Long protectionTypeId, String externalIdentifier,
                            String title, String authority) {
        this.jurisdictionId = jurisdictionId;
        this.protectionTypeId = protectionTypeId;
        this.externalIdentifier = externalIdentifier;
        this.title = title;
        this.authority = authority;
        this.archived = false;
    }

    public void update(Long jurisdictionId, Long protectionTypeId, String externalIdentifier,
                       String title, String authority) {
        this.jurisdictionId = jurisdictionId;
        this.protectionTypeId = protectionTypeId;
        this.externalIdentifier = externalIdentifier;
        this.title = title;
        this.authority = authority;
    }

    public void archive() { this.archived = true; }

    public Long getProtectionRecordId() { return protectionRecordId; }
    public Long getJurisdictionId() { return jurisdictionId; }
    public Long getProtectionTypeId() { return protectionTypeId; }
    public String getExternalIdentifier() { return externalIdentifier; }
    public String getTitle() { return title; }
    public String getAuthority() { return authority; }
    public boolean isArchived() { return archived; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
}
