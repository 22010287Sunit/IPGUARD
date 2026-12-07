package com.ipguard.domain.patent;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.time.LocalDate;

@Entity
@Table(name = "source_reference")
public class SourceReference {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "source_reference_id", nullable = false)
    private Long sourceReferenceId;
    @Column(name = "data_provider_id")
    private Long dataProviderId;
    @Column(name = "source_name", nullable = false, length = 250)
    private String sourceName;
    @Column(name = "source_type", nullable = false, length = 40)
    private String sourceType;
    @Column(name = "uri", length = 2000)
    private String uri;
    @Column(name = "reference_identifier", length = 300)
    private String referenceIdentifier;
    @Column(name = "retrieved_at", columnDefinition = "timestamp(6)")
    private Instant retrievedAt;
    @Column(name = "effective_date")
    private LocalDate effectiveDate;
    @Column(name = "citation", length = 1000)
    private String citation;
    @Column(name = "content_hash", length = 64)
    private String contentHash;
    @Column(name = "notes", columnDefinition = "text")
    private String notes;

    protected SourceReference() { }
    public SourceReference(Long dataProviderId, String sourceName, String sourceType, String uri,
                          String referenceIdentifier, Instant retrievedAt, LocalDate effectiveDate,
                          String citation, String contentHash, String notes) {
        this.dataProviderId = dataProviderId;
        this.sourceName = sourceName;
        this.sourceType = sourceType;
        this.uri = uri;
        this.referenceIdentifier = referenceIdentifier;
        this.retrievedAt = retrievedAt;
        this.effectiveDate = effectiveDate;
        this.citation = citation;
        this.contentHash = contentHash;
        this.notes = notes;
    }
    public Long getSourceReferenceId() { return sourceReferenceId; }
    public Long getDataProviderId() { return dataProviderId; }
    public String getSourceName() { return sourceName; }
    public String getSourceType() { return sourceType; }
    public String getUri() { return uri; }
    public String getReferenceIdentifier() { return referenceIdentifier; }
    public Instant getRetrievedAt() { return retrievedAt; }
    public LocalDate getEffectiveDate() { return effectiveDate; }
    public String getCitation() { return citation; }
    public String getContentHash() { return contentHash; }
    public String getNotes() { return notes; }
}
