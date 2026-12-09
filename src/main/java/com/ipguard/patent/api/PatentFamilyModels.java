package com.ipguard.patent.api;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import java.time.Instant;

public final class PatentFamilyModels {
    private PatentFamilyModels() { }

    public record CreateFamilyRequest(@NotBlank @Size(max = 200) String name, String description) { }

    public record AddFamilyMemberRequest(@NotNull @Positive Long patentId,
            @NotBlank @Size(max = 40) String membershipBasis, @Positive Long sourceReferenceId) { }

    public record UpdateFamilyMemberRequest(@NotBlank @Size(max = 40) String membershipBasis,
            @Positive Long sourceReferenceId) { }

    public record FamilyReviewDecisionRequest(
            @NotBlank @Pattern(regexp = "CONFIRMED|REJECTED") String decision) { }

    public record PatentFamilyResponse(long familyId, String name, String description,
            long createdByUserId, Instant createdAt) { }

    public record FamilyMembershipResponse(long familyId, long patentId, String membershipBasis,
            String reviewState, Long sourceReferenceId, long addedByUserId, Instant addedAt,
            Long reviewedByUserId, Instant reviewedAt) { }
}
