package com.ipguard.bootstrap;

import com.ipguard.domain.identity.AppUser;
import com.ipguard.domain.identity.Role;
import com.ipguard.domain.identity.UserRoleAssignment;
import com.ipguard.repository.identity.AppUserRepository;
import com.ipguard.repository.identity.RoleRepository;
import com.ipguard.repository.identity.UserRoleAssignmentRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

@Service
public class BootstrapAdminService {

    private static final Logger LOGGER = LoggerFactory.getLogger(BootstrapAdminService.class);
    private static final String BOOTSTRAP_LOCK = "ipguard.bootstrap-admin";
    private static final int LOCK_TIMEOUT_SECONDS = 30;

    private final AppUserRepository appUserRepository;
    private final RoleRepository roleRepository;
    private final UserRoleAssignmentRepository assignmentRepository;
    private final JdbcTemplate jdbcTemplate;
    private final PasswordEncoder passwordEncoder;

    public BootstrapAdminService(
            AppUserRepository appUserRepository,
            RoleRepository roleRepository,
            UserRoleAssignmentRepository assignmentRepository,
            JdbcTemplate jdbcTemplate,
            PasswordEncoder passwordEncoder) {
        this.appUserRepository = appUserRepository;
        this.roleRepository = roleRepository;
        this.assignmentRepository = assignmentRepository;
        this.jdbcTemplate = jdbcTemplate;
        this.passwordEncoder = passwordEncoder;
    }

    @Transactional
    public void bootstrap(String email, String displayName, String rawPassword) {
        acquireStartupLock();
        releaseLockAfterTransaction();

        if (appUserRepository.count() > 0) {
            LOGGER.info("Bootstrap admin skipped: users already exist.");
            return;
        }

        requireBootstrapValue(email, "BOOTSTRAP_ADMIN_EMAIL");
        requireBootstrapValue(displayName, "BOOTSTRAP_ADMIN_DISPLAY_NAME");
        requireBootstrapValue(rawPassword, "BOOTSTRAP_ADMIN_PASSWORD");

        Role adminRole = roleRepository.findByRoleKey("ADMIN")
                .orElseThrow(() -> new IllegalStateException(
                        "Cannot bootstrap admin: the ADMIN role is missing from the migrated database."));

        AppUser admin = appUserRepository.saveAndFlush(
                new AppUser(email, passwordEncoder.encode(rawPassword), displayName, "ACTIVE"));

        jdbcTemplate.query("SELECT user_id FROM app_user WHERE user_id=? FOR UPDATE",
                rs -> rs.next() ? rs.getLong(1) : null, admin.getUserId());
        Integer existingGlobalAdmin = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM user_role_assignment " +
                        "WHERE user_id=? AND role_id=? AND scope_type='GLOBAL' AND portfolio_id IS NULL AND matter_id IS NULL " +
                        "AND (expires_at IS NULL OR expires_at>UTC_TIMESTAMP(6)) FOR UPDATE",
                Integer.class, admin.getUserId(), adminRole.getRoleId());
        if (existingGlobalAdmin != null && existingGlobalAdmin > 0) {
            throw new IllegalStateException("Bootstrap user already has an active global administrator assignment.");
        }

        assignmentRepository.saveAndFlush(
                new UserRoleAssignment(admin, adminRole, "GLOBAL", admin));

        jdbcTemplate.update(
                "INSERT INTO audit_event " +
                        "(actor_user_id, entity_type, entity_id, action, occurred_at, " +
                        "before_json, after_json, reason) " +
                        "VALUES (NULL, 'app_user', ?, 'BOOTSTRAP_ADMIN_CREATED', UTC_TIMESTAMP(6), " +
                        "NULL, JSON_OBJECT('userId', ?, 'email', ?), 'Initial administrator bootstrap')",
                admin.getUserId(), admin.getUserId(), admin.getEmail());
    }

    private void acquireStartupLock() {
        Integer acquired = jdbcTemplate.queryForObject(
                "SELECT GET_LOCK(?, ?)", Integer.class, BOOTSTRAP_LOCK, LOCK_TIMEOUT_SECONDS);
        if (acquired == null || acquired != 1) {
            throw new IllegalStateException(
                    "Cannot bootstrap admin: timed out waiting for the startup lock. Retry application startup.");
        }
    }

    private void releaseLockAfterTransaction() {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            throw new IllegalStateException("Cannot bootstrap admin outside a synchronized transaction.");
        }

        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCompletion(int status) {
                jdbcTemplate.queryForObject("SELECT RELEASE_LOCK(?)", Integer.class, BOOTSTRAP_LOCK);
            }
        });
    }

    private void requireBootstrapValue(String value, String variableName) {
        if (value == null || value.isBlank()) {
            throw new IllegalStateException("Cannot bootstrap admin: required environment variable "
                    + variableName + " is missing or blank while app_user is empty.");
        }
    }
}
