package com.ipguard.domain.patent;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

import java.time.Instant;
import java.time.LocalDate;

@Entity
@Table(name = "patent_status_observation", uniqueConstraints = @UniqueConstraint(
        name = "uq_patent_status_observation_supersedes", columnNames = "supersedes_observation_id"),
        indexes = @Index(name = "ix_patent_status_observation_patent_verification_observed",
                columnList = "patent_id,verification_state,observed_at"))
public class PatentStatusObservation {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "status_observation_id", nullable = false)
    private Long statusObservationId;
    @Column(name = "patent_id", nullable = false)
    private Long patentId;
    @Column(name = "standard_status_code_id")
    private Long standardStatusCodeId;
    @Column(name = "source_reference_id")
    private Long sourceReferenceId;
    @Column(name = "raw_status", nullable = false, length = 300)
    private String rawStatus;
    @Column(name = "status_effective_date")
    private LocalDate statusEffectiveDate;
    @Column(name = "observed_at", nullable = false, columnDefinition = "timestamp(6)")
    private Instant observedAt;
    @Column(name = "recorded_at", nullable = false, columnDefinition = "timestamp(6)")
    private Instant recordedAt;
    @Column(name = "recorded_by_user_id", nullable = false)
    private Long recordedByUserId;
    @Column(name = "verification_state", nullable = false, length = 20)
    private String verificationState;
    @Column(name = "verified_by_user_id")
    private Long verifiedByUserId;
    @Column(name = "verified_at", columnDefinition = "timestamp(6)")
    private Instant verifiedAt;
    @Column(name = "supersedes_observation_id")
    private Long supersedesObservationId;
    @Column(name = "correction_reason", length = 1000)
    private String correctionReason;
    @Column(name = "notes", columnDefinition = "text")
    private String notes;

    protected PatentStatusObservation() { }
    public PatentStatusObservation(Long patentId, Long standardStatusCodeId, Long sourceReferenceId,
                                   String rawStatus, LocalDate statusEffectiveDate, Instant observedAt,
                                   Instant recordedAt, Long recordedByUserId, Long supersedesObservationId,
                                   String correctionReason, String notes) {
        this.patentId = patentId;
        this.standardStatusCodeId = standardStatusCodeId;
        this.sourceReferenceId = sourceReferenceId;
        this.rawStatus = rawStatus;
        this.statusEffectiveDate = statusEffectiveDate;
        this.observedAt = observedAt;
        this.recordedAt = recordedAt;
        this.recordedByUserId = recordedByUserId;
        this.verificationState = "UNVERIFIED";
        this.supersedesObservationId = supersedesObservationId;
        this.correctionReason = correctionReason;
        this.notes = notes;
    }
    public void submit() { this.verificationState = "PENDING_REVIEW"; }
    public void decide(String decision, Long reviewerId, Instant verifiedAt) {
        this.verificationState = decision;
        this.verifiedByUserId = reviewerId;
        this.verifiedAt = verifiedAt;
    }
    public Long getStatusObservationId() { return statusObservationId; }
    public Long getPatentId() { return patentId; }
    public Long getStandardStatusCodeId() { return standardStatusCodeId; }
    public Long getSourceReferenceId() { return sourceReferenceId; }
    public String getRawStatus() { return rawStatus; }
    public LocalDate getStatusEffectiveDate() { return statusEffectiveDate; }
    public Instant getObservedAt() { return observedAt; }
    public Instant getRecordedAt() { return recordedAt; }
    public Long getRecordedByUserId() { return recordedByUserId; }
    public String getVerificationState() { return verificationState; }
    public Long getVerifiedByUserId() { return verifiedByUserId; }
    public Instant getVerifiedAt() { return verifiedAt; }
    public Long getSupersedesObservationId() { return supersedesObservationId; }
    public String getCorrectionReason() { return correctionReason; }
    public String getNotes() { return notes; }
}
