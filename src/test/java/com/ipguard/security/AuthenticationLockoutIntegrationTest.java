package com.ipguard.security;

import org.junit.jupiter.api.Test;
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
