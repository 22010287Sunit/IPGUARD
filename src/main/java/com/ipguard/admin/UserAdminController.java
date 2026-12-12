package com.ipguard.admin;

import com.ipguard.admin.UserManagementModels.CreateUserRequest;
import com.ipguard.admin.UserManagementModels.StatusRequest;
import com.ipguard.admin.UserManagementModels.UserPage;
import com.ipguard.admin.UserManagementModels.UserResponse;
import com.ipguard.admin.UserManagementModels.PasswordChangeRequirementResponse;
import com.ipguard.admin.UserManagementModels.TemporaryPasswordRequest;
import com.ipguard.admin.UserManagementModels.PasswordResetResponse;
import com.ipguard.product.service.ProductApiExceptions.BadRequest;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.net.URI;
import java.util.Map;

@RestController
@RequestMapping("/api/admin/users")
public class UserAdminController {
    private final UserAdminService users;

    public UserAdminController(UserAdminService users) { this.users = users; }

    @PostMapping
    public ResponseEntity<UserResponse> create(@Valid @RequestBody CreateUserRequest request, Authentication authentication) {
        UserResponse response = users.create(request, authentication);
        return ResponseEntity.created(URI.create("/api/admin/users/" + response.userId())).body(response);
    }

    @GetMapping
    public UserPage list(@RequestParam(defaultValue = "0") int page,
                         @RequestParam(defaultValue = "25") int size, Authentication authentication) {
        return users.list(page, size, authentication);
    }

    @PatchMapping("/{userId}/status")
    public UserResponse status(@PathVariable long userId, @Valid @RequestBody StatusRequest request,
                               Authentication authentication) {
        return users.setStatus(userId, request.status(), authentication);
    }

    @PostMapping("/{userId}/unlock")
    public UserResponse unlock(@PathVariable long userId, Authentication authentication) {
        return users.unlock(userId, authentication);
    }

    @PostMapping("/{userId}/require-password-change")
    public PasswordChangeRequirementResponse requirePasswordChange(@PathVariable long userId, Authentication authentication) {
        return users.requirePasswordChange(userId, authentication);
    }

    @PostMapping("/{userId}/reset-password")
    public ResponseEntity<?> resetPassword(@PathVariable long userId,
                                           @RequestBody TemporaryPasswordRequest request,
                                           Authentication authentication) {
        try {
            return ResponseEntity.ok(users.resetPassword(userId, request == null ? null : request.temporaryPassword(), authentication));
        } catch (BadRequest exception) {
            return ResponseEntity.badRequest().body(Map.of("error", exception.getMessage()));
        }
    }
}
