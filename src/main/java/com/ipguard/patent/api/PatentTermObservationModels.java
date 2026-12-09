package com.ipguard.patent.api;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

public final class PatentTermObservationModels {
    private PatentTermObservationModels() { }
    public record CreateRequest(@NotBlank String dateKind,@NotNull LocalDate dateValue,@NotBlank String calculationKind,
            @Size(max=100) String ruleVersion,@Positive Long sourceReferenceId,@Positive Long supersedesObservationId,
            @Size(max=1000) String correctionReason) { }
    public record Response(Long id,Long patentId,String dateKind,LocalDate dateValue,String calculationKind,
            String ruleVersion,Long sourceReferenceId,Long recordedByUserId,Instant recordedAt,String verificationState,
            Long verifiedByUserId,Instant verifiedAt,Long supersedesObservationId,String correctionReason,
            boolean superseded,Long supersededBy) { }
    public record CurrentResponse(Response selected,List<Response> competing,boolean conflict,boolean fallback) { }
    public record DecisionRequest(@NotBlank String decision) { }
}
