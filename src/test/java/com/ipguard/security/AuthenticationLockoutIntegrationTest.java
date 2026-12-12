package com.ipguard.security;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@Testcontainers
@SpringBootTest
@AutoConfigureMockMvc
class AuthenticationLockoutIntegrationTest {
    private static final String ADMIN_EMAIL = "lockout-admin@example.invalid";
    private static final String ADMIN_PASSWORD = "lockout-admin-password";
    private static final String INITIAL_PASSWORD = "LockoutUserPassword#123";
    private static final String REPLACEMENT_PASSWORD = "ReplacementPassword#456";

    @Container
    static final MySQLContainer<?> MYSQL = new MySQLContainer<>("mysql:8.4")
            .withDatabaseName("ipguard_lockout_test").withUsername("lockout_test").withPassword("lockout_test");

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", MYSQL::getJdbcUrl);
        registry.add("spring.datasource.username", MYSQL::getUsername);
        registry.add("spring.datasource.password", MYSQL::getPassword);
        registry.add("BOOTSTRAP_ADMIN_EMAIL", () -> ADMIN_EMAIL);
        registry.add("BOOTSTRAP_ADMIN_DISPLAY_NAME", () -> "Lockout Test Admin");
        registry.add("BOOTSTRAP_ADMIN_PASSWORD", () -> ADMIN_PASSWORD);
        registry.add("ipguard.security.max-failed-logins", () -> 5);
    }

    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;
    @Autowired PasswordEncoder encoder;

    @Test
    void disabledAccountSessionIsRejectedAndInvalidatedBeforeReenable() throws Exception {
        String email = "disabled-session-" + UUID.randomUUID() + "@example.invalid";
        jdbc.update("INSERT INTO app_user(email,password_hash,display_name,account_status) VALUES (?,?,?,'ACTIVE')",
                email, encoder.encode(INITIAL_PASSWORD), "Disabled Session User");
        long userId = jdbc.queryForObject("SELECT user_id FROM app_user WHERE email=?", Long.class, email);
        MockHttpSession userSession = login(email, INITIAL_PASSWORD);
        MockHttpSession admin = login(ADMIN_EMAIL, ADMIN_PASSWORD);

        mvc.perform(patch("/api/admin/users/{id}/status", userId).session(admin).with(csrf())
                        .contentType("application/json").content("{\"status\":\"DISABLED\"}"))
                .andExpect(status().isOk());
        mvc.perform(get("/api/auth/me").session(userSession)).andExpect(status().isUnauthorized());

        mvc.perform(patch("/api/admin/users/{id}/status", userId).session(admin).with(csrf())
                        .contentType("application/json").content("{\"status\":\"ACTIVE\"}"))
                .andExpect(status().isOk());
        mvc.perform(get("/api/auth/me").session(userSession)).andExpect(status().isUnauthorized());
        login(email, INITIAL_PASSWORD);
    }

    @ParameterizedTest
    @ValueSource(strings = {"/api/products", "/api/portfolios", "/api/auth/logout"})
    void requiredPasswordChangeBlocksNonAllowlistedRoutes(String path) throws Exception {
        String email = "restricted-route-" + UUID.randomUUID() + "@example.invalid";
        jdbc.update("INSERT INTO app_user(email,password_hash,display_name,account_status,must_change_password) VALUES (?,?,?,'ACTIVE',TRUE)",
                email, encoder.encode(INITIAL_PASSWORD), "Restricted Route User");
        MockHttpSession session = login(email, INITIAL_PASSWORD);
        mvc.perform(get(path).session(session)).andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error").value("PASSWORD_CHANGE_REQUIRED"))
                .andExpect(jsonPath("$.code").value("PASSWORD_CHANGE_REQUIRED"));
    }

    @Test
    void administratorCanRequirePasswordReplacementWithoutChangingPasswordOrLeakingSecrets() throws Exception {
        String email = "required-change-" + UUID.randomUUID() + "@example.invalid";
        jdbc.update("INSERT INTO app_user(email,password_hash,display_name,account_status) VALUES (?,?,?,'ACTIVE')",
                email, encoder.encode(INITIAL_PASSWORD), "Required Change User");
        long userId = jdbc.queryForObject("SELECT user_id FROM app_user WHERE email=?", Long.class, email);
        String originalHash = jdbc.queryForObject("SELECT password_hash FROM app_user WHERE user_id=?", String.class, userId);
        MockHttpSession existingSession = login(email, INITIAL_PASSWORD);
        mvc.perform(post("/api/auth/complete-required-password-change").session(existingSession).with(csrf())
                        .contentType("application/json").content("{\"newPassword\":\"" + REPLACEMENT_PASSWORD + "\"}"))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("PASSWORD_CHANGE_NOT_REQUIRED"));

        MockHttpSession admin = login(ADMIN_EMAIL, ADMIN_PASSWORD);
        long adminId = jdbc.queryForObject("SELECT user_id FROM app_user WHERE email=?", Long.class, ADMIN_EMAIL);
        mvc.perform(post("/api/admin/users/{id}/require-password-change", adminId).session(admin).with(csrf()))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("CANNOT_REQUIRE_SELF"));
        mvc.perform(post("/api/admin/users/{id}/require-password-change", userId + 999999).session(admin).with(csrf()))
                .andExpect(status().isNotFound());

        String disabledEmail = "required-disabled-" + UUID.randomUUID() + "@example.invalid";
        jdbc.update("INSERT INTO app_user(email,password_hash,display_name,account_status) VALUES (?,?,?,'DISABLED')",
                disabledEmail, encoder.encode(INITIAL_PASSWORD), "Disabled User");
        long disabledId = jdbc.queryForObject("SELECT user_id FROM app_user WHERE email=?", Long.class, disabledEmail);
        mvc.perform(post("/api/admin/users/{id}/require-password-change", disabledId).session(admin).with(csrf()))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("USER_NOT_ACTIVE"));

        String analystEmail = "required-analyst-" + UUID.randomUUID() + "@example.invalid";
        jdbc.update("INSERT INTO app_user(email,password_hash,display_name,account_status) VALUES (?,?,?,'ACTIVE')",
                analystEmail, encoder.encode("AnalystPassword#123"), "Analyst");
        long analystId = jdbc.queryForObject("SELECT user_id FROM app_user WHERE email=?", Long.class, analystEmail);
        long analystRoleId = jdbc.queryForObject("SELECT role_id FROM role WHERE role_key='IP_ANALYST'", Long.class);
        jdbc.update("INSERT INTO user_role_assignment(user_id,role_id,scope_type,granted_by_user_id) VALUES (?,?,'GLOBAL',?)",
                analystId, analystRoleId, adminId);
        mvc.perform(post("/api/admin/users/{id}/require-password-change", userId)
                        .session(login(analystEmail, "AnalystPassword#123")).with(csrf()))
                .andExpect(status().isForbidden());

        for (int i = 0; i < 2; i++) {
            mvc.perform(post("/api/admin/users/{id}/require-password-change", userId).session(admin).with(csrf()))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.userId").value(userId))
                    .andExpect(jsonPath("$.mustChangePassword").value(true));
        }
        assertThat(jdbc.queryForObject("SELECT password_hash FROM app_user WHERE user_id=?", String.class, userId)).isEqualTo(originalHash);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM audit_event WHERE entity_id=? AND action='PASSWORD_CHANGE_REQUIRED_BY_ADMIN'", Integer.class, userId)).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT actor_user_id FROM audit_event WHERE entity_id=? AND action='PASSWORD_CHANGE_REQUIRED_BY_ADMIN'", Long.class, userId)).isEqualTo(adminId);
        String auditPayload = jdbc.queryForObject("SELECT CONCAT(COALESCE(before_json,''),COALESCE(after_json,'')) FROM audit_event WHERE entity_id=? AND action='PASSWORD_CHANGE_REQUIRED_BY_ADMIN'", String.class, userId);
        assertThat(auditPayload).contains("mustChangePassword").doesNotContain(originalHash, INITIAL_PASSWORD, REPLACEMENT_PASSWORD);

        mvc.perform(get("/api/auth/me").session(existingSession)).andExpect(status().isUnauthorized());
        MockHttpSession freshSession = login(email, INITIAL_PASSWORD);
        mvc.perform(get("/api/auth/me").session(freshSession)).andExpect(status().isOk())
                .andExpect(jsonPath("$.mustChangePassword").value(true));
        mvc.perform(get("/api/admin/users").session(freshSession)).andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("PASSWORD_CHANGE_REQUIRED"));
    }

    @Test
    void adminTemporaryPasswordResetCoversActiveAndLockedUsers() throws Exception {
        String email = "temporary-reset-" + UUID.randomUUID() + "@example.invalid";
        jdbc.update("INSERT INTO app_user(email,password_hash,display_name,account_status) VALUES (?,?,?,'ACTIVE')",
                email, encoder.encode(INITIAL_PASSWORD), "Temporary Reset User");
        long userId = jdbc.queryForObject("SELECT user_id FROM app_user WHERE email=?", Long.class, email);
        String oldHash = jdbc.queryForObject("SELECT password_hash FROM app_user WHERE user_id=?", String.class, userId);
        MockHttpSession oldSession = login(email, INITIAL_PASSWORD);
        MockHttpSession admin = login(ADMIN_EMAIL, ADMIN_PASSWORD);
        String temporaryPassword = "TemporaryPassword#789";

        mvc.perform(post("/api/admin/users/{id}/reset-password", userId).session(admin).with(csrf())
                        .contentType("application/json").content("{\"temporaryPassword\":\"short\"}"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.error").exists());
        mvc.perform(post("/api/admin/users/{id}/reset-password", userId).session(admin).with(csrf())
                        .contentType("application/json").content("{\"temporaryPassword\":\"LongPasswordWithoutSpecial123\"}"))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/api/admin/users/{id}/reset-password", userId).session(admin).with(csrf())
                        .contentType("application/json").content("{\"temporaryPassword\":\"" + "A".repeat(73) + "#\"}"))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/api/admin/users/{id}/reset-password", userId + 999999).session(admin).with(csrf())
                        .contentType("application/json").content("{\"temporaryPassword\":\"" + temporaryPassword + "\"}"))
                .andExpect(status().isNotFound());
        long adminId = jdbc.queryForObject("SELECT user_id FROM app_user WHERE email=?", Long.class, ADMIN_EMAIL);
        mvc.perform(post("/api/admin/users/{id}/reset-password", adminId).session(admin).with(csrf())
                        .contentType("application/json").content("{\"temporaryPassword\":\"" + temporaryPassword + "\"}"))
                .andExpect(status().isBadRequest());

        String analystEmail = "reset-analyst-" + UUID.randomUUID() + "@example.invalid";
        jdbc.update("INSERT INTO app_user(email,password_hash,display_name,account_status) VALUES (?,?,?,'ACTIVE')",
                analystEmail, encoder.encode("AnalystPassword#123"), "Analyst");
        long analystId = jdbc.queryForObject("SELECT user_id FROM app_user WHERE email=?", Long.class, analystEmail);
        long analystRoleId = jdbc.queryForObject("SELECT role_id FROM role WHERE role_key='IP_ANALYST'", Long.class);
        jdbc.update("INSERT INTO user_role_assignment(user_id,role_id,scope_type,granted_by_user_id) VALUES (?,?,'GLOBAL',?)", analystId, analystRoleId, adminId);
        mvc.perform(post("/api/admin/users/{id}/reset-password", userId).session(login(analystEmail, "AnalystPassword#123")).with(csrf())
                        .contentType("application/json").content("{\"temporaryPassword\":\"" + temporaryPassword + "\"}"))
                .andExpect(status().isForbidden());
        mvc.perform(post("/api/admin/users/{id}/reset-password", userId).with(csrf())
                        .contentType("application/json").content("{\"temporaryPassword\":\"" + temporaryPassword + "\"}"))
                .andExpect(status().isUnauthorized());

        mvc.perform(post("/api/admin/users/{id}/reset-password", userId).session(admin).with(csrf())
                        .contentType("application/json").content("{\"temporaryPassword\":\"" + temporaryPassword + "\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.userId").value(userId))
                .andExpect(jsonPath("$.mustChangePassword").value(true)).andExpect(jsonPath("$.status").value("ACTIVE"));
        String newHash = jdbc.queryForObject("SELECT password_hash FROM app_user WHERE user_id=?", String.class, userId);
        assertThat(newHash).isNotEqualTo(oldHash);
        assertThat(encoder.matches(temporaryPassword, newHash)).isTrue();
        assertThat(jdbc.queryForObject("SELECT must_change_password FROM app_user WHERE user_id=?", Boolean.class, userId)).isTrue();
        mvc.perform(get("/api/auth/me").session(oldSession)).andExpect(status().isUnauthorized());
        MockHttpSession fresh = login(email, temporaryPassword);
        mvc.perform(get("/api/admin/users").session(fresh)).andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("PASSWORD_CHANGE_REQUIRED"));
        mvc.perform(post("/api/auth/complete-required-password-change").session(fresh).with(csrf())
                        .contentType("application/json").content("{\"newPassword\":\"" + REPLACEMENT_PASSWORD + "\"}"))
                .andExpect(status().isOk());

        String lockedEmail = "temporary-locked-" + UUID.randomUUID() + "@example.invalid";
        jdbc.update("INSERT INTO app_user(email,password_hash,display_name,account_status,failed_login_attempts,locked_at) " +
                        "VALUES (?,?,?,'LOCKED',5,UTC_TIMESTAMP(6))", lockedEmail, encoder.encode(INITIAL_PASSWORD), "Locked User");
        long lockedId = jdbc.queryForObject("SELECT user_id FROM app_user WHERE email=?", Long.class, lockedEmail);
        String disabledEmail = "temporary-disabled-" + UUID.randomUUID() + "@example.invalid";
        jdbc.update("INSERT INTO app_user(email,password_hash,display_name,account_status) VALUES (?,?,?,'DISABLED')",
                disabledEmail, encoder.encode(INITIAL_PASSWORD), "Disabled Reset User");
        long disabledId = jdbc.queryForObject("SELECT user_id FROM app_user WHERE email=?", Long.class, disabledEmail);
        mvc.perform(post("/api/admin/users/{id}/reset-password", disabledId).session(admin).with(csrf())
                        .contentType("application/json").content("{\"temporaryPassword\":\"" + temporaryPassword + "\"}"))
                .andExpect(status().isConflict());
        mvc.perform(post("/api/admin/users/{id}/reset-password", lockedId).session(admin).with(csrf())
                        .contentType("application/json").content("{\"temporaryPassword\":\"" + temporaryPassword + "\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("ACTIVE"));
        assertThat(jdbc.queryForObject("SELECT failed_login_attempts FROM app_user WHERE user_id=?", Integer.class, lockedId)).isZero();
        assertThat(jdbc.queryForObject("SELECT locked_at IS NULL FROM app_user WHERE user_id=?", Boolean.class, lockedId)).isTrue();
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM audit_event WHERE entity_id=? AND action='PASSWORD_RESET_BY_ADMIN'", Integer.class, userId)).isEqualTo(1);
        String audit = jdbc.queryForObject("SELECT CONCAT(COALESCE(before_json,''),COALESCE(after_json,'')) FROM audit_event WHERE entity_id=? AND action='PASSWORD_RESET_BY_ADMIN'", String.class, userId);
        assertThat(audit).contains("accountStatus", "mustChangePassword").doesNotContain(temporaryPassword, oldHash, newHash);
        login(lockedEmail, temporaryPassword);
    }

    @Test
    void failedLoginsLockAccountAdminUnlockRequiresPasswordChangeAndInvalidatesOldSession() throws Exception {
        String email = "lockout-" + UUID.randomUUID() + "@example.invalid";
        jdbc.update("INSERT INTO app_user(email,password_hash,display_name,account_status) VALUES (?,?,?,'ACTIVE')",
                email, encoder.encode(INITIAL_PASSWORD), "Lockout User");
        long userId = jdbc.queryForObject("SELECT user_id FROM app_user WHERE email=?", Long.class, email);

        MockHttpSession oldSession = login(email, INITIAL_PASSWORD);
        for (int i = 0; i < 2; i++) {
            mvc.perform(post("/api/auth/login").with(csrf()).contentType("application/json")
                            .content(loginBody(email, "incorrect-password")))
                    .andExpect(status().isUnauthorized());
        }
        assertThat(jdbc.queryForObject("SELECT failed_login_attempts FROM app_user WHERE user_id=?", Integer.class, userId)).isEqualTo(2);
        login(email, INITIAL_PASSWORD);
        assertThat(jdbc.queryForObject("SELECT failed_login_attempts FROM app_user WHERE user_id=?", Integer.class, userId)).isZero();

        for (int i = 1; i <= 4; i++) {
            MvcResult failure = mvc.perform(post("/api/auth/login").with(csrf()).contentType("application/json")
                            .content(loginBody(email, "incorrect-password")))
                    .andExpect(status().isUnauthorized())
                    .andExpect(jsonPath("$.attemptsRemaining").value(5 - i)).andReturn();
            assertThat(failure.getResponse().getContentAsString()).contains(i == 4
                    ? "Invalid email or password. This is your last attempt."
                    : "Invalid email or password. You have " + (5 - i) + " attempts remaining.");
        }
        mvc.perform(post("/api/auth/login").with(csrf()).contentType("application/json")
                        .content(loginBody(email, "incorrect-password")))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error").value("Your account has been locked due to repeated unsuccessful login attempts. Please contact your administrator."))
                .andExpect(jsonPath("$.code").value("ACCOUNT_LOCKED"));
        assertThat(jdbc.queryForObject("SELECT account_status FROM app_user WHERE user_id=?", String.class, userId)).isEqualTo("LOCKED");
        assertThat(jdbc.queryForObject("SELECT failed_login_attempts FROM app_user WHERE user_id=?", Integer.class, userId)).isEqualTo(5);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM audit_event WHERE entity_id=? AND action='ACCOUNT_LOCKED'", Integer.class, userId)).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT actor_user_id IS NULL FROM audit_event WHERE entity_id=? AND action='ACCOUNT_LOCKED'", Boolean.class, userId)).isTrue();

        mvc.perform(get("/api/auth/me").session(oldSession)).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/auth/login").with(csrf()).contentType("application/json")
                        .content(loginBody(email, "incorrect-password")))
                .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("INVALID_CREDENTIALS"));
        mvc.perform(post("/api/auth/login").with(csrf()).contentType("application/json")
                        .content(loginBody(email, INITIAL_PASSWORD)))
                .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("ACCOUNT_LOCKED"));
        assertThat(jdbc.queryForObject("SELECT failed_login_attempts FROM app_user WHERE user_id=?", Integer.class, userId)).isEqualTo(5);

        MockHttpSession admin = login(ADMIN_EMAIL, ADMIN_PASSWORD);
        long adminId = jdbc.queryForObject("SELECT user_id FROM app_user WHERE email=?", Long.class, ADMIN_EMAIL);
        String analystEmail = "lockout-analyst-" + UUID.randomUUID() + "@example.invalid";
        jdbc.update("INSERT INTO app_user(email,password_hash,display_name,account_status) VALUES (?,?,?,'ACTIVE')",
                analystEmail, encoder.encode("LockoutAnalystPassword#123"), "Lockout Analyst");
        long analystId = jdbc.queryForObject("SELECT user_id FROM app_user WHERE email=?", Long.class, analystEmail);
        long analystRoleId = jdbc.queryForObject("SELECT role_id FROM role WHERE role_key='IP_ANALYST'", Long.class);
        jdbc.update("INSERT INTO user_role_assignment(user_id,role_id,scope_type,granted_by_user_id) VALUES (?,?,'GLOBAL',?)",
                analystId, analystRoleId, adminId);
        MockHttpSession analyst = login(analystEmail, "LockoutAnalystPassword#123");
        mvc.perform(post("/api/admin/users/{id}/unlock", userId).session(analyst).with(csrf()))
                .andExpect(status().isForbidden());
        mvc.perform(post("/api/admin/users/{id}/unlock", adminId).session(admin).with(csrf()))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("ACCOUNT_NOT_LOCKED"));
        mvc.perform(patch("/api/admin/users/{id}/status", userId).session(admin).with(csrf())
                        .contentType("application/json").content("{\"status\":\"ACTIVE\"}"))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("ACCOUNT_LOCKED"));
        mvc.perform(post("/api/admin/users/{id}/unlock", userId).session(admin).with(csrf()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("ACTIVE"));
        assertThat(jdbc.queryForObject("SELECT failed_login_attempts FROM app_user WHERE user_id=?", Integer.class, userId)).isZero();
        assertThat(jdbc.queryForObject("SELECT locked_at IS NULL FROM app_user WHERE user_id=?", Boolean.class, userId)).isTrue();
        assertThat(jdbc.queryForObject("SELECT must_change_password FROM app_user WHERE user_id=?", Boolean.class, userId)).isTrue();
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM audit_event WHERE entity_id=? AND action='ACCOUNT_UNLOCKED'", Integer.class, userId)).isEqualTo(1);
        MockHttpSession requiredChange = login(email, INITIAL_PASSWORD);
        mvc.perform(post("/api/auth/complete-required-password-change").session(admin).with(csrf())
                        .contentType("application/json").content("{\"newPassword\":\"" + REPLACEMENT_PASSWORD + "\"}"))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("PASSWORD_CHANGE_NOT_REQUIRED"));
        mvc.perform(get("/api/auth/me").session(requiredChange)).andExpect(status().isOk())
                .andExpect(jsonPath("$.mustChangePassword").value(true));
        mvc.perform(get("/api/admin/users").session(requiredChange))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("PASSWORD_CHANGE_REQUIRED"));
        mvc.perform(post("/api/auth/complete-required-password-change").session(requiredChange).with(csrf())
                        .contentType("application/json").content("{\"newPassword\":\"" + INITIAL_PASSWORD + "\"}"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("PASSWORD_REUSE"));
        mvc.perform(post("/api/auth/complete-required-password-change").session(requiredChange).with(csrf())
                        .contentType("application/json").content("{\"newPassword\":\"weak\"}"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("INVALID_PASSWORD"));
        MockHttpSession logoutSession = login(email, INITIAL_PASSWORD);
        mvc.perform(post("/api/auth/logout").session(logoutSession).with(csrf())).andExpect(status().isNoContent());
        mvc.perform(post("/api/auth/complete-required-password-change").session(requiredChange).with(csrf())
                        .contentType("application/json").content("{\"newPassword\":\"" + REPLACEMENT_PASSWORD + "\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.mustChangePassword").value(false));
        mvc.perform(get("/api/auth/me").session(requiredChange)).andExpect(status().isOk())
                .andExpect(jsonPath("$.mustChangePassword").value(false));
        assertThat(encoder.matches(REPLACEMENT_PASSWORD,
                jdbc.queryForObject("SELECT password_hash FROM app_user WHERE user_id=?", String.class, userId))).isTrue();
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM audit_event WHERE entity_id=? AND action='PASSWORD_CHANGED'", Integer.class, userId)).isEqualTo(1);
        mvc.perform(post("/api/auth/login").with(csrf()).contentType("application/json")
                        .content(loginBody(email, INITIAL_PASSWORD)))
                .andExpect(status().isUnauthorized());
        login(email, REPLACEMENT_PASSWORD);
        assertThat(jdbc.queryForObject("SELECT failed_login_attempts FROM app_user WHERE user_id=?", Integer.class, userId)).isZero();
    }

    private MockHttpSession login(String email, String password) throws Exception {
        MvcResult result = mvc.perform(post("/api/auth/login").with(csrf()).contentType("application/json")
                        .content(loginBody(email, password)))
                .andExpect(status().isOk()).andReturn();
        return (MockHttpSession) result.getRequest().getSession(false);
    }

    private String loginBody(String email, String password) {
        return "{\"email\":\"" + email + "\",\"password\":\"" + password + "\"}";
    }
}
