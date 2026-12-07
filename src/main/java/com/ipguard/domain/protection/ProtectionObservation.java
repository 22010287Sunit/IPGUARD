package com.ipguard.domain.protection;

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
@Table(name = "protection_observation", uniqueConstraints = @UniqueConstraint(
        name = "uq_protection_observation_supersedes", columnNames = "supersedes_observation_id"), indexes = {
        @Index(name = "ix_protection_observation_record_verification_observed",
                columnList = "protection_record_id,verification_state,observed_at"),
        @Index(name = "ix_protection_observation_source_reference", columnList = "source_reference_id")
})
public class ProtectionObservation {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "protection_observation_id", nullable = false)
    private Long protectionObservationId;

    @Column(name = "protection_record_id", nullable = false)
    private Long protectionRecordId;

    @Column(name = "reported_status", nullable = false, length = 100)
    private String reportedStatus;

    @Column(name = "start_date")
    private LocalDate startDate;

    @Column(name = "end_date")
    private LocalDate endDate;

    @Column(name = "date_semantics", length = 40)
    private String dateSemantics;

    @Column(name = "source_reference_id")
    private Long sourceReferenceId;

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

    protected ProtectionObservation() { }

    public ProtectionObservation(Long protectionRecordId, String reportedStatus, LocalDate startDate,
                                 LocalDate endDate, String dateSemantics, Long sourceReferenceId,
                                 Instant observedAt, Instant recordedAt, Long recordedByUserId,
                                 Long supersedesObservationId, String correctionReason) {
        this.protectionRecordId = protectionRecordId;
        this.reportedStatus = reportedStatus;
        this.startDate = startDate;
        this.endDate = endDate;
        this.dateSemantics = dateSemantics;
        this.sourceReferenceId = sourceReferenceId;
        this.observedAt = observedAt;
        this.recordedAt = recordedAt;
        this.recordedByUserId = recordedByUserId;
        this.verificationState = "UNVERIFIED";
        this.supersedesObservationId = supersedesObservationId;
        this.correctionReason = correctionReason;
    }

    public void submit() { this.verificationState = "PENDING_REVIEW"; }

    public void decide(String decision, Long reviewerId, Instant verifiedAt) {
        if (!"VERIFIED".equals(decision) && !"REJECTED".equals(decision)) {
            throw new IllegalArgumentException("Decision must be VERIFIED or REJECTED.");
        }
        if (!"PENDING_REVIEW".equals(verificationState)) {
            throw new IllegalStateException("Only PENDING_REVIEW observations can be decided.");
        }
        this.verificationState = decision;
        this.verifiedByUserId = reviewerId;
        this.verifiedAt = verifiedAt;
    }

    public Long getProtectionObservationId() { return protectionObservationId; }
    public Long getProtectionRecordId() { return protectionRecordId; }
    public String getReportedStatus() { return reportedStatus; }
    public LocalDate getStartDate() { return startDate; }
    public LocalDate getEndDate() { return endDate; }
    public String getDateSemantics() { return dateSemantics; }
    public Long getSourceReferenceId() { return sourceReferenceId; }
    public Instant getObservedAt() { return observedAt; }
    public Instant getRecordedAt() { return recordedAt; }
    public Long getRecordedByUserId() { return recordedByUserId; }
    public String getVerificationState() { return verificationState; }
    public Long getVerifiedByUserId() { return verifiedByUserId; }
    public Instant getVerifiedAt() { return verifiedAt; }
    public Long getSupersedesObservationId() { return supersedesObservationId; }
    public String getCorrectionReason() { return correctionReason; }
}
