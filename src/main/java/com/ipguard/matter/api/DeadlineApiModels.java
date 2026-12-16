package com.ipguard.matter.api;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;

public final class DeadlineApiModels {
    private DeadlineApiModels() { }
    public record CreateDeadlineRequest(Long taskId, Long matterId, Long patentId, Long protectionRecordId,
            @NotBlank @Size(max = 40) String deadlineKind, @NotBlank @Size(max = 20) String origin,
            @NotNull LocalDate dueDate, LocalTime dueTime, @Size(max = 100) String timezone,
            Long sourceReferenceId, String verificationState) { }
    public record SupersedeDeadlineRequest(@NotNull LocalDate dueDate, LocalTime dueTime,
            @Size(max = 100) String timezone, @NotBlank @Size(max = 1000) String reason,
            Long sourceReferenceId) { }
    public record TransitionDeadlineRequest(@NotBlank @Size(max = 20) String status) { }
    public record VerifyDeadlineRequest(@NotBlank @Size(max = 20) String verificationState,
            @Size(max = 1000) String reason) { }
    public record DeadlineResponse(long id, Long taskId, Long matterId, Long patentId, Long protectionRecordId,
            String deadlineKind, String origin, LocalDate dueDate, LocalTime dueTime, String timezone,
            String status, Long sourceReferenceId, String verificationState, long recordedByUserId,
            Long verifiedByUserId, Long supersededDeadlineId, String reason, Instant createdAt, Instant updatedAt) { }
}
