package com.ipguard.protection.api;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

public final class ProtectionApiModels {
    private ProtectionApiModels() { }

    public record ProtectionTypeResponse(Long id, String code, String label, String mechanismClass,
                                         String description, boolean active) { }

    public record ProtectionRecordRequest(
            @NotBlank @Size(max = 20) String jurisdictionCode,
            @NotBlank @Size(max = 50) String protectionTypeCode,
            @Size(max = 200) String externalIdentifier,
            @Size(max = 500) String title,
            @Size(max = 200) String authority) { }

    public record ProtectionRecordResponse(Long id, String jurisdictionCode, String protectionTypeCode,
            String protectionTypeLabel, String externalIdentifier, String title, String authority,
            boolean archived, Instant createdAt, Instant updatedAt, String disclaimer) { }

    public record ProtectionProductRequest(
            @NotBlank @Size(max = 40) String associationBasis,
            Long sourceReferenceId,
            @NotBlank @Size(max = 20) String reviewState) { }

    public record ProtectionProductResponse(Long protectionRecordId, Long productId,
            String associationBasis, Long sourceReferenceId, String reviewState, Instant createdAt,
            String disclaimer) { }

    public record CreateProtectionObservationRequest(
            @NotBlank @Size(max = 100) String reportedStatus,
            LocalDate startDate,
            LocalDate endDate,
            @Size(max = 40) String dateSemantics,
            Long sourceReferenceId,
            @NotNull Instant observedAt,
            Long supersedesObservationId,
            @Size(max = 1000) String correctionReason) { }

    public record ProtectionObservationResponse(Long id, Long protectionRecordId, String reportedStatus,
            LocalDate startDate, LocalDate endDate, String dateSemantics, Long sourceReferenceId,
            Instant observedAt, Instant recordedAt, Long recordedByUserId, String recordedBy,
            String verificationState, Long verifiedByUserId, String verifiedBy, Instant verifiedAt,
            Long supersedesObservationId, String correctionReason, boolean superseded, Long supersededBy,
            String disclaimer) { }

    public record CurrentProtectionObservationResponse(ProtectionObservationResponse current,
            List<ProtectionObservationResponse> competing, boolean conflict, boolean meetsThreshold,
            String disclaimer) { }

}
