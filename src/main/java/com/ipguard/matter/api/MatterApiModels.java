package com.ipguard.matter.api;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.time.LocalDate;

public final class MatterApiModels {
    private MatterApiModels() { }

    public record CreateMatterRequest(
            @NotBlank @Size(max = 100) String matterNumber,
            @NotBlank @Size(max = 300) String title,
            @NotBlank @Size(max = 40) String matterType,
            Long jurisdictionId,
            @NotNull Long ownerUserId,
            @NotBlank @Size(max = 30) String confidentialityClassification,
            @NotNull LocalDate openedOn) { }

    public record UpdateMatterRequest(
            @NotBlank @Size(max = 100) String matterNumber,
            @NotBlank @Size(max = 300) String title,
            @NotBlank @Size(max = 40) String matterType,
            Long jurisdictionId,
            @NotNull Long ownerUserId,
            @NotBlank @Size(max = 30) String confidentialityClassification,
            @NotNull LocalDate openedOn) { }

    public record TransitionRequest(@NotBlank @Size(max = 30) String status) { }
    public record MatterResponse(long id, Long jurisdictionId, String matterNumber, String title,
            String matterType, String status, long ownerUserId, String confidentialityClassification,
            LocalDate openedOn, LocalDate closedOn, Instant createdAt, Instant updatedAt) { }
    public record MatterOwnerOptionResponse(long userId, String displayName) { }
    public record MatterLinkRequest(@Size(max = 1000) String relationshipNote) { }
    public record ProductLinkResponse(long productId, String productCode, String name,
            String relationshipNote, Instant addedAt) { }
    public record PatentLinkResponse(long patentId, String jurisdictionCode, String identifierDisplay,
            String title, String relationshipNote, Instant addedAt) { }
    public record ProtectionLinkResponse(long protectionRecordId, String externalIdentifier,
            String title, String relationshipNote, Instant addedAt) { }
}
