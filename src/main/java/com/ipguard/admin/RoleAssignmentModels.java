package com.ipguard.admin;

import jakarta.validation.constraints.Future;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.util.List;
import java.util.Map;

public final class RoleAssignmentModels {
    private RoleAssignmentModels() { }

    public record CreateRoleAssignmentRequest(
            @NotBlank @Size(max = 40) String roleKey,
            String scopeType,
            Long portfolioId,
            Long matterId,
            @Future Instant expiresAt) {
        public CreateRoleAssignmentRequest {
            if (scopeType == null || scopeType.isBlank()) scopeType = matterId != null ? "MATTER" : "PORTFOLIO";
        }
    }

    public record RoleAssignmentResponse(long assignmentId, long targetUserId, String targetUserEmail,
            String roleKey, String scopeType, Long portfolioId, Long matterId, Instant expiresAt,
            long grantedByUserId, Instant grantedAt) { }

    public record RoleAssignmentOptionsResponse(Map<String, List<String>> grantableRolesByScope) { }
}
