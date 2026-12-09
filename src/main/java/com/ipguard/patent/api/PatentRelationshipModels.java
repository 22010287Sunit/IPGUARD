package com.ipguard.patent.api;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.time.LocalDate;

public final class PatentRelationshipModels {
    private PatentRelationshipModels() { }
    public record CreateRequest(@NotNull @Positive Long fromPatentId,@NotNull @Positive Long toPatentId,
            @NotBlank @Size(max=40) String relationshipType,@Positive Long sourceReferenceId,LocalDate effectiveDate) { }
    public record UpdateRequest(@Positive Long sourceReferenceId,LocalDate effectiveDate) { }
    public record DecisionRequest(@NotBlank String decision) { }
    public record Response(Long id,Long fromPatentId,Long toPatentId,String relationshipType,String reviewState,
            Long sourceReferenceId,LocalDate effectiveDate,Long createdByUserId,Instant createdAt,Instant updatedAt) { }
}
