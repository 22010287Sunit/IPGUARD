package com.ipguard.admin;

import com.ipguard.admin.UserManagementModels.*;
import com.ipguard.domain.identity.AppUser;
import com.ipguard.product.service.AuditEventWriter;
import com.ipguard.product.service.GlobalPermissionAuthorizer;
import com.ipguard.product.service.ProductApiExceptions.BadRequest;
import com.ipguard.product.service.ProductApiExceptions.Conflict;
import com.ipguard.product.service.ProductApiExceptions.Duplicate;
import com.ipguard.product.service.ProductApiExceptions.NotFound;
import com.ipguard.repository.identity.AppUserRepository;
import org.springframework.data.domain.PageRequest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.ArrayList;
import java.util.HashMap;

@Service
public class UserAdminService {
    private final AppUserRepository users;
    private final JdbcTemplate jdbc;
    private final PasswordEncoder passwordEncoder;
    private final PasswordPolicy passwordPolicy;
    private final GlobalPermissionAuthorizer authorizer;
    private final AuditEventWriter audit;

    public UserAdminService(AppUserRepository users, JdbcTemplate jdbc, PasswordEncoder passwordEncoder,
                            PasswordPolicy passwordPolicy, GlobalPermissionAuthorizer authorizer, AuditEventWriter audit) {
        this.users = users;
        this.jdbc = jdbc;
        this.passwordEncoder = passwordEncoder;
        this.passwordPolicy = passwordPolicy;
        this.authorizer = authorizer;
        this.audit = audit;
    }

    @Transactional
    public UserResponse create(CreateUserRequest request, Authentication authentication) {
        long actorId = authorizer.requireGlobal(authentication, "ADMINISTER");
        String email = request.email().trim().toLowerCase(Locale.ROOT);
        String displayName = request.displayName().trim();
        if (!email.matches("(?i)^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$") || email.length() > 320)
            throw new BadRequest("A valid email address of at most 320 characters is required.", "INVALID_EMAIL");
        if (displayName.isBlank() || displayName.length() > 200)
            throw new BadRequest("Display name must contain 1 to 200 characters.", "INVALID_DISPLAY_NAME");
        passwordPolicy.validate(request.password());
        if (users.existsByEmail(email)) throw new Duplicate("A user with this email already exists.", "DUPLICATE_EMAIL");

        AppUser newUser = new AppUser(email, passwordEncoder.encode(request.password()), displayName, "ACTIVE");
        newUser.setMustChangePassword(true);
        AppUser user = users.saveAndFlush(newUser);
        UserResponse response = new UserResponse(user.getUserId(), user.getEmail(), user.getDisplayName(), user.getAccountStatus());
        audit.write(actorId, "app_user", user.getUserId(), "USER_CREATED", null, response);
        return response;
    }

    @Transactional(readOnly = true)
    public UserPage list(int page, int size, Authentication authentication) {
        authorizer.requireGlobal(authentication, "ADMINISTER");
        if (page < 0 || size < 1 || size > 100)
            throw new BadRequest("page must be nonnegative and size must be between 1 and 100.", "INVALID_PAGE");
        var usersPage = users.findAllByOrderByUserIdAsc(PageRequest.of(page, size));
        List<AppUser> pageUsers = usersPage.getContent();
        Map<Long, List<RoleAssignment>> assignmentsByUser = new HashMap<>();
        pageUsers.forEach(user -> assignmentsByUser.put(user.getUserId(), new ArrayList<>()));
        if (!pageUsers.isEmpty()) {
            String placeholders = String.join(",", java.util.Collections.nCopies(pageUsers.size(), "?"));
            Object[] ids = pageUsers.stream().map(AppUser::getUserId).toArray();
            jdbc.query("SELECT a.user_id,a.assignment_id,r.role_key,a.scope_type,a.portfolio_id,a.matter_id,a.expires_at " +
                            "FROM user_role_assignment a JOIN role r ON r.role_id=a.role_id " +
                            "WHERE a.user_id IN (" + placeholders + ") AND (a.expires_at IS NULL OR a.expires_at>UTC_TIMESTAMP(6)) " +
                            "ORDER BY a.user_id,a.assignment_id",
                    rs -> {
                        while (rs.next()) {
                            assignmentsByUser.get(rs.getLong("user_id")).add(new RoleAssignment(
                                    rs.getLong("assignment_id"), rs.getString("role_key"), rs.getString("scope_type"),
                                    (Long) rs.getObject("portfolio_id"), (Long) rs.getObject("matter_id"),
                                    rs.getTimestamp("expires_at") == null ? null : rs.getTimestamp("expires_at").toInstant()));
                        }
                    }, ids);
        }
        List<UserListItem> content = pageUsers.stream().map(user -> new UserListItem(user.getUserId(), user.getEmail(),
                user.getDisplayName(), user.getAccountStatus(), user.getLastLoginAt(), user.getCreatedAt(),
                user.getFailedLoginAttempts(), user.getLockedAt(), user.isMustChangePassword(),
                assignmentsByUser.get(user.getUserId()))).toList();
        return new UserPage(content, page, size, usersPage.getTotalElements(), usersPage.getTotalPages());
    }

    @Transactional
    public UserResponse setStatus(long userId, String requestedStatus, Authentication authentication) {
        long actorId = authorizer.requireGlobal(authentication, "ADMINISTER");
        String status = requestedStatus == null ? "" : requestedStatus.trim().toUpperCase(Locale.ROOT);
        if (!status.equals("ACTIVE") && !status.equals("DISABLED"))
            throw new BadRequest("Status must be ACTIVE or DISABLED. Locked accounts must use the unlock operation.", "INVALID_ACCOUNT_STATUS");

        jdbc.query("SELECT user_id FROM app_user WHERE account_status='ACTIVE' FOR UPDATE", (rs) -> { while (rs.next()) { /* lock active users */ } });
        AppUser user = users.findById(userId).orElseThrow(() -> new NotFound("User", userId));
        if (user.getAccountStatus().equals("LOCKED"))
            throw new Conflict("Locked accounts must be unlocked using the unlock operation.", "ACCOUNT_LOCKED");
        if (status.equals("DISABLED") && actorId == userId)
            throw new BadRequest("Administrators cannot disable their own account.", "CANNOT_DISABLE_SELF");
        String before = user.getAccountStatus();
        if (before.equals(status)) return new UserResponse(userId, user.getEmail(), user.getDisplayName(), before);

        if (status.equals("DISABLED") && isActiveGlobalAdmin(userId) && countOtherActiveGlobalAdmins(userId) == 0)
            throw new Conflict("The last active global administrator cannot be disabled.", "LAST_GLOBAL_ADMIN");

        user.setAccountStatus(status);
        users.saveAndFlush(user);
        UserResponse response = new UserResponse(userId, user.getEmail(), user.getDisplayName(), status);
        audit.write(actorId, "app_user", userId, status.equals("DISABLED") ? "USER_DISABLED" : "USER_ENABLED",
                new StatusAudit(before), new StatusAudit(status));
        return response;
    }

    @Transactional
    public UserResponse unlock(long userId, Authentication authentication) {
        long actorId = authorizer.requireGlobal(authentication, "ADMINISTER");
        AppUser user = users.findByIdForUpdate(userId).orElseThrow(() -> new NotFound("User", userId));
        if (!user.getAccountStatus().equals("LOCKED"))
            throw new Conflict("Only locked accounts can be unlocked.", "ACCOUNT_NOT_LOCKED");
        if (actorId == userId) throw new BadRequest("Administrators cannot unlock their own account.", "CANNOT_UNLOCK_SELF");
        jdbc.update("UPDATE app_user SET account_status='ACTIVE',failed_login_attempts=0,locked_at=NULL,must_change_password=TRUE WHERE user_id=?", userId);
        audit.write(actorId, "app_user", userId, "ACCOUNT_UNLOCKED",
                new UnlockAudit("LOCKED", user.getFailedLoginAttempts(), user.getLockedAt(), user.isMustChangePassword()),
                new UnlockAudit("ACTIVE", 0, null, true));
        return new UserResponse(userId, user.getEmail(), user.getDisplayName(), "ACTIVE");
    }

    @Transactional
    public PasswordChangeRequirementResponse requirePasswordChange(long userId, Authentication authentication) {
        long actorId = authorizer.requireGlobal(authentication, "ADMINISTER");
        if (actorId == userId)
            throw new BadRequest("Administrators cannot require a password change for their own account.", "CANNOT_REQUIRE_SELF");
        AppUser user = users.findByIdForUpdate(userId).orElseThrow(() -> new NotFound("User", userId));
        if (!"ACTIVE".equals(user.getAccountStatus()))
            throw new Conflict("Password replacement can only be required for an active account.", "USER_NOT_ACTIVE");
        boolean alreadyRequired = user.isMustChangePassword();
        if (!alreadyRequired) {
            jdbc.update("UPDATE app_user SET must_change_password=TRUE WHERE user_id=?", userId);
            audit.write(actorId, "app_user", userId, "PASSWORD_CHANGE_REQUIRED_BY_ADMIN",
                    new PasswordRequirementAudit(false), new PasswordRequirementAudit(true));
        }
        return new PasswordChangeRequirementResponse(userId, true);
    }

    @Transactional
    public PasswordResetResponse resetPassword(long userId, String temporaryPassword, Authentication authentication) {
        long actorId = authorizer.requireGlobal(authentication, "ADMINISTER");
        if (actorId == userId) throw new BadRequest("Administrators cannot reset their own password.", "CANNOT_RESET_SELF");
        AppUser user = users.findByIdForUpdate(userId).orElseThrow(() -> new NotFound("User", userId));
        String beforeStatus = user.getAccountStatus();
        if (!beforeStatus.equals("ACTIVE") && !beforeStatus.equals("LOCKED"))
            throw new Conflict("Password reset is allowed only for ACTIVE or LOCKED accounts.", "USER_NOT_RESETTABLE");
        passwordPolicy.validate(temporaryPassword);

        boolean unlocked = beforeStatus.equals("LOCKED");
        String afterStatus = "ACTIVE";
        jdbc.update("UPDATE app_user SET password_hash=?,must_change_password=TRUE,failed_login_attempts=0," +
                        "account_status='ACTIVE',locked_at=NULL WHERE user_id=?",
                passwordEncoder.encode(temporaryPassword), userId);
        audit.write(actorId, "app_user", userId, "PASSWORD_RESET_BY_ADMIN",
                new PasswordResetAudit(beforeStatus, user.isMustChangePassword(), false),
                new PasswordResetAudit(afterStatus, true, unlocked));
        return new PasswordResetResponse(userId, true, afterStatus);
    }

    boolean isActiveGlobalAdmin(long userId) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM user_role_assignment a JOIN role r ON r.role_id=a.role_id " +
                "WHERE a.user_id=? AND a.scope_type='GLOBAL' AND a.portfolio_id IS NULL AND a.matter_id IS NULL " +
                "AND r.role_key='ADMIN' AND (a.expires_at IS NULL OR a.expires_at>UTC_TIMESTAMP(6))", Integer.class, userId) > 0;
    }

    int countOtherActiveGlobalAdmins(long userId) {
        return jdbc.queryForObject("SELECT COUNT(DISTINCT u.user_id) FROM app_user u " +
                "JOIN user_role_assignment a ON a.user_id=u.user_id JOIN role r ON r.role_id=a.role_id " +
                "WHERE u.account_status='ACTIVE' AND u.user_id<>? AND a.scope_type='GLOBAL' " +
                "AND a.portfolio_id IS NULL AND a.matter_id IS NULL AND r.role_key='ADMIN' " +
                "AND (a.expires_at IS NULL OR a.expires_at>UTC_TIMESTAMP(6))", Integer.class, userId);
    }

    private record StatusAudit(String accountStatus) { }
    private record PasswordRequirementAudit(boolean mustChangePassword) { }
    private record PasswordResetAudit(String accountStatus, boolean mustChangePassword, boolean unlocked) { }
    private record UnlockAudit(String accountStatus, int failedLoginAttempts, java.time.Instant lockedAt,
                               boolean mustChangePassword) { }
}
