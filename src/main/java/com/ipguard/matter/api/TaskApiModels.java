package com.ipguard.matter.api;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.util.List;

public final class TaskApiModels {
    private TaskApiModels() { }
    public record CreateTaskRequest(Long matterId, Long patentId, Long protectionRecordId,
            @NotBlank @Size(max = 250) String title, String description,
            @NotBlank @Size(max = 20) String priority) { }
    public record UpdateTaskRequest(@NotBlank @Size(max = 250) String title, String description,
            @NotBlank @Size(max = 20) String priority) { }
    public record TransitionTaskRequest(@NotBlank @Size(max = 20) String status) { }
    public record TaskAssigneeResponse(long userId, String email, String displayName, String status,
            Long assignedByUserId, Instant assignedAt) { }
    public record TaskAssigneeOptionResponse(long userId, String displayName, String email) { }
    public record TaskResponse(long id, Long matterId, Long patentId, Long protectionRecordId,
            String title, String description, String status, String priority, long createdByUserId,
            Instant createdAt, Instant completedAt, List<TaskAssigneeResponse> assignees) { }
}
