package com.ipguard.admin;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.util.List;

public final class UserManagementModels {
    private UserManagementModels() { }

    public record CreateUserRequest(@NotBlank @Size(max = 1000) String email,
                                    @NotBlank @Size(max = 400) String displayName,
                                    @NotBlank String password) { }

    public record UserResponse(long userId, String email, String displayName, String status) { }

    public record PasswordChangeRequirementResponse(long userId, boolean mustChangePassword) { }

    public record TemporaryPasswordRequest(@NotBlank String temporaryPassword) { }

    public record PasswordResetResponse(long userId, boolean mustChangePassword, String status) { }

    public record StatusRequest(@NotBlank String status) { }

    public record RoleAssignment(long assignmentId, String roleKey, String scopeType,
                                 Long portfolioId, Long matterId, Instant expiresAt) { }

    public record UserListItem(long userId, String email, String displayName, String accountStatus,
                               Instant lastLoginAt, Instant createdAt, int failedLoginAttempts, Instant lockedAt,
                               boolean mustChangePassword, List<RoleAssignment> roleAssignments) { }

    public record UserPage(List<UserListItem> content, int page, int size, long totalElements, int totalPages) { }
}
