package com.ipguard.patent.api;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

public final class PatentApiModels {
    private PatentApiModels() { }

    public record CreatePatentRequest(
            @NotBlank @Size(max = 20) String jurisdictionCode,
            @NotBlank @Pattern(regexp = "APPLICATION|GRANT") String recordKind,
            @NotBlank @Size(max = 200) String identifierDisplay,
            @Size(max = 1000) String title,
            @Size(max = 500) String applicant,
            @Size(max = 500) String owner,
            LocalDate filingDate,
            LocalDate publicationDate,
            LocalDate grantDate) { }

    public record UpdatePatentDescriptionRequest(
            @Size(max = 1000) String title,
            @Size(max = 500) String applicant,
            @Size(max = 500) String owner,
            LocalDate filingDate,
            LocalDate publicationDate,
            LocalDate grantDate) { }

    public record PatentRecordResponse(Long id, String jurisdictionCode, String recordKind,
            String normalizedIdentifier, String identifierDisplay, String title, String applicant,
            String owner, LocalDate filingDate, LocalDate publicationDate, LocalDate grantDate,
            boolean archived, Instant createdAt, Instant updatedAt) { }

    public record CreateSourceReferenceRequest(
            Long dataProviderId,
            @NotBlank @Size(max = 250) String sourceName,
            @NotBlank @Size(max = 40) String sourceType,
            @Size(max = 2000) String uri,
            @Size(max = 300) String referenceIdentifier,
            Instant retrievedAt,
            LocalDate effectiveDate,
            @Size(max = 1000) String citation,
            @Pattern(regexp = "[a-fA-F0-9]{64}") String contentHash,
            String notes) { }

    public record SourceReferenceResponse(Long id, Long dataProviderId, String sourceName, String sourceType,
            String uri, String referenceIdentifier, Instant retrievedAt, LocalDate effectiveDate,
            String citation, String contentHash, String notes) { }

    public record CreateStatusObservationRequest(
            @NotBlank @Size(max = 300) String rawStatus,
            Long standardStatusCodeId,
            Long sourceReferenceId,
            LocalDate statusEffectiveDate,
            @NotNull Instant observedAt,
            Long supersedesObservationId,
            @Size(max = 1000) String correctionReason,
            String notes) { }

    public record VerificationDecisionRequest(
            @NotBlank @Pattern(regexp = "VERIFIED|REJECTED") String decision) { }

    public record StatusObservationView(Long id, Long patentId, String rawStatus,
            Long standardStatusCodeId, String standardStatusCode, Long sourceReferenceId,
            LocalDate statusEffectiveDate, Instant observedAt, Instant recordedAt,
            Long recordedByUserId, String recordedBy, String verificationState,
            Long verifiedByUserId, String verifiedBy, Instant verifiedAt,
            Long supersedesObservationId, String correctionReason, String notes,
            boolean superseded, Long supersededBy) { }

    public record CurrentStatusResponse(StatusObservationView selected,
            List<StatusObservationView> competing, boolean conflict, boolean fallback) { }
}
