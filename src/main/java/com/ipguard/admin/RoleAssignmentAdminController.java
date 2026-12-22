package com.ipguard.admin;

import com.ipguard.admin.RoleAssignmentModels.CreateRoleAssignmentRequest;
import com.ipguard.admin.RoleAssignmentModels.RoleAssignmentResponse;
import com.ipguard.admin.RoleAssignmentModels.RoleAssignmentOptionsResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.net.URI;

@RestController
@RequestMapping("/api/admin")
public class RoleAssignmentAdminController {
    private final RoleAssignmentAdminService assignments;

    public RoleAssignmentAdminController(RoleAssignmentAdminService assignments) {
        this.assignments = assignments;
    }

    @GetMapping("/role-assignment-options")
    public RoleAssignmentOptionsResponse options(Authentication authentication) {
        return assignments.grantableRoles(authentication);
    }

    @PostMapping("/users/{userId}/role-assignments")
    public ResponseEntity<RoleAssignmentResponse> create(@PathVariable @Positive long userId,
            @Valid @RequestBody CreateRoleAssignmentRequest request, Authentication authentication) {
        RoleAssignmentResponse response = assignments.create(userId, request, authentication);
        return ResponseEntity.created(URI.create("/api/admin/role-assignments/" + response.assignmentId()))
                .body(response);
    }

    @DeleteMapping("/role-assignments/{assignmentId}")
    public ResponseEntity<Void> revoke(@PathVariable @Positive long assignmentId, Authentication authentication) {
        long targetUserId = assignments.targetUserId(assignmentId);
        assignments.revoke(targetUserId, assignmentId, authentication);
        return ResponseEntity.noContent().build();
    }
}
