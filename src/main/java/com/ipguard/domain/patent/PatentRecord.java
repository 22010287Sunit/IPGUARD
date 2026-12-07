package com.ipguard.domain.patent;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.Instant;
import java.time.LocalDate;

@Entity
@Table(name = "patent_record", uniqueConstraints = @UniqueConstraint(
        name = "uq_patent_record_identity", columnNames = {"jurisdiction_id", "normalized_identifier", "record_kind"}),
        indexes = @Index(name = "ix_patent_record_normalized_identifier", columnList = "normalized_identifier"))
public class PatentRecord {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "patent_id", nullable = false)
    private Long patentId;
    @Column(name = "jurisdiction_id", nullable = false)
    private Long jurisdictionId;
    @Column(name = "record_kind", nullable = false, length = 20)
    private String recordKind;
    @Column(name = "normalized_identifier", nullable = false, length = 160)
    private String normalizedIdentifier;
    @Column(name = "identifier_display", nullable = false, length = 200)
    private String identifierDisplay;
    @Column(name = "title", length = 1000)
    private String title;
    @Column(name = "applicant", length = 500)
    private String applicant;
    @Column(name = "owner", length = 500)
    private String owner;
    @Column(name = "filing_date")
    private LocalDate filingDate;
    @Column(name = "publication_date")
    private LocalDate publicationDate;
    @Column(name = "grant_date")
    private LocalDate grantDate;
    @Column(name = "archived", nullable = false)
    private boolean archived;
    @Column(name = "created_by_user_id")
    private Long createdByUserId;
    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false, columnDefinition = "timestamp(6)")
    private Instant createdAt;
    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false, columnDefinition = "timestamp(6)")
    private Instant updatedAt;

    protected PatentRecord() { }
    public PatentRecord(Long jurisdictionId, String recordKind, String normalizedIdentifier,
                        String identifierDisplay, String title, String applicant, String owner,
                        LocalDate filingDate, LocalDate publicationDate, LocalDate grantDate, Long createdByUserId) {
        this.jurisdictionId = jurisdictionId;
        this.recordKind = recordKind;
        this.normalizedIdentifier = normalizedIdentifier;
        this.identifierDisplay = identifierDisplay;
        this.title = title;
        this.applicant = applicant;
        this.owner = owner;
        this.filingDate = filingDate;
        this.publicationDate = publicationDate;
        this.grantDate = grantDate;
        this.createdByUserId = createdByUserId;
        this.archived = false;
    }
    public void updateDescription(String title, String applicant, String owner, LocalDate filingDate,
                                  LocalDate publicationDate, LocalDate grantDate) {
        this.title = title;
        this.applicant = applicant;
        this.owner = owner;
        this.filingDate = filingDate;
        this.publicationDate = publicationDate;
        this.grantDate = grantDate;
    }
    public void archive() { this.archived = true; }
    public Long getPatentId() { return patentId; }
    public Long getJurisdictionId() { return jurisdictionId; }
    public String getRecordKind() { return recordKind; }
    public String getNormalizedIdentifier() { return normalizedIdentifier; }
    public String getIdentifierDisplay() { return identifierDisplay; }
    public String getTitle() { return title; }
    public String getApplicant() { return applicant; }
    public String getOwner() { return owner; }
    public LocalDate getFilingDate() { return filingDate; }
    public LocalDate getPublicationDate() { return publicationDate; }
    public LocalDate getGrantDate() { return grantDate; }
    public boolean isArchived() { return archived; }
    public Long getCreatedByUserId() { return createdByUserId; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
}
