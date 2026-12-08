package com.ipguard.admin;

import jakarta.validation.constraints.Future;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import java.time.Instant;

public final class RoleAssignmentModels {
    private RoleAssignmentModels() { }

    public record CreateRoleAssignmentRequest(
            @NotBlank @Size(max = 40) String roleKey,
            @NotNull @Positive Long portfolioId,
            @Future Instant expiresAt) { }

    public record RoleAssignmentResponse(long assignmentId, long targetUserId, String targetUserEmail,
            String roleKey, String scopeType, long portfolioId, Instant expiresAt,
            long grantedByUserId, Instant grantedAt) { }
}
