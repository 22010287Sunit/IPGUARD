package com.ipguard.admin;

import com.ipguard.domain.identity.AppUser;
import com.ipguard.domain.identity.Role;
import com.ipguard.domain.identity.UserRoleAssignment;
import com.ipguard.repository.identity.AppUserRepository;
import com.ipguard.repository.identity.RoleRepository;
import com.ipguard.repository.identity.UserRoleAssignmentRepository;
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
class UserManagementIntegrationTest {
    private static final String ADMIN_EMAIL = "user-management-admin@example.invalid";
    private static final String ADMIN_PASSWORD = "test-only-admin-password";

    @Container static final MySQLContainer<?> MYSQL = new MySQLContainer<>("mysql:8.4")
            .withDatabaseName("ipguard_user_management_test")
            .withUsername("user_management_test")
            .withPassword("user_management_test");

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", MYSQL::getJdbcUrl);
        registry.add("spring.datasource.username", MYSQL::getUsername);
        registry.add("spring.datasource.password", MYSQL::getPassword);
        registry.add("BOOTSTRAP_ADMIN_EMAIL", () -> ADMIN_EMAIL);
        registry.add("BOOTSTRAP_ADMIN_DISPLAY_NAME", () -> "User Management Admin");
        registry.add("BOOTSTRAP_ADMIN_PASSWORD", () -> ADMIN_PASSWORD);
    }

    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;
    @Autowired PasswordEncoder encoder;
    @Autowired AppUserRepository users;
    @Autowired RoleRepository roles;
    @Autowired UserRoleAssignmentRepository assignments;

    @Test
    void administratorCanProvisionManageAndAssignRolesWithoutLeakingSecrets() throws Exception {
        mvc.perform(get("/api/admin/users")).andExpect(status().isUnauthorized());
        MockHttpSession admin = login(ADMIN_EMAIL, ADMIN_PASSWORD);
        String suffix = UUID.randomUUID().toString();
        String submittedEmail = "  New.User-" + suffix + "@Example.COM  ";
        String normalizedEmail = submittedEmail.trim().toLowerCase(java.util.Locale.ROOT);
        String password = "InitialPassword#123";
        String request = "{\"email\":\"" + submittedEmail
                + "\",\"displayName\":\" Example User \","
                + "\"password\":\"" + password + "\"}";

        MvcResult created = mvc.perform(post("/api/admin/users").session(admin).with(csrf())
                        .contentType("application/json").content(request))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.email").value(normalizedEmail))
                .andExpect(jsonPath("$.displayName").value("Example User"))
                .andExpect(jsonPath("$.status").value("ACTIVE"))
                .andExpect(jsonPath("$.password").doesNotExist())
                .andExpect(jsonPath("$.passwordHash").doesNotExist()).andReturn();
        long userId = Long.parseLong(com.jayway.jsonpath.JsonPath.read(created.getResponse().getContentAsString(), "$.userId").toString());
        users.findById(userId).orElseThrow();
        assertThat(encoder.matches(password, jdbc.queryForObject("SELECT password_hash FROM app_user WHERE user_id=?", String.class, userId))).isTrue();

        mvc.perform(post("/api/admin/users").session(admin).with(csrf()).contentType("application/json").content(request))
                .andExpect(status().isConflict());
        mvc.perform(post("/api/admin/users").session(admin).with(csrf()).contentType("application/json")
                .content("{\"email\":\"bad-email\",\"displayName\":\"User\",\"password\":\"InitialPassword#123\"}"))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/api/admin/users").session(admin).with(csrf()).contentType("application/json")
                .content("{\"email\":\"valid-" + suffix + "@example.invalid\",\"displayName\":\"   \","
                        + "\"password\":\"InitialPassword#123\"}"))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/api/admin/users").session(admin).with(csrf()).contentType("application/json")
                .content("{\"email\":\"weak-" + suffix + "@example.invalid\",\"displayName\":\"Weak\",\"password\":\"weakpassword\"}"))
                .andExpect(status().isBadRequest());

        String list = mvc.perform(get("/api/admin/users?page=0&size=10").session(admin))
                .andExpect(status().isOk()).andExpect(jsonPath("$.content[?(@.userId == " + userId + ")]").exists())
                .andReturn().getResponse().getContentAsString();
        assertThat(list).doesNotContain("passwordHash", "password_hash");
        mvc.perform(get("/api/admin/users?page=0&size=101").session(admin)).andExpect(status().isBadRequest());

        mvc.perform(patch("/api/admin/users/{id}/status", userId).session(admin).with(csrf())
                        .contentType("application/json").content("{\"status\":\"DISABLED\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("DISABLED"));
        mvc.perform(patch("/api/admin/users/{id}/status", userId).session(admin).with(csrf())
                        .contentType("application/json").content("{\"status\":\"ACTIVE\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("ACTIVE"));
        mvc.perform(patch("/api/admin/users/{id}/status", userId).session(admin).with(csrf())
                        .contentType("application/json").content("{\"status\":\"INVITED\"}"))
                .andExpect(status().isBadRequest());
        mvc.perform(patch("/api/admin/users/{id}/status", userId + 999999).session(admin).with(csrf())
                        .contentType("application/json").content("{\"status\":\"DISABLED\"}"))
                .andExpect(status().isNotFound());
        mvc.perform(patch("/api/admin/users/{id}/status", userId(ADMIN_EMAIL)).session(admin).with(csrf())
                        .contentType("application/json").content("{\"status\":\"DISABLED\"}"))
                .andExpect(status().isBadRequest());

        mvc.perform(post("/api/admin/users/{id}/role-assignments", userId).session(admin).with(csrf())
                        .contentType("application/json").content("{\"roleKey\":\"ADMIN\",\"scopeType\":\"GLOBAL\"}"))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.scopeType").value("GLOBAL"));
        mvc.perform(post("/api/admin/users/{id}/role-assignments", userId).session(admin).with(csrf())
                        .contentType("application/json").content("{\"roleKey\":\"ADMIN\",\"scopeType\":\"PORTFOLIO\",\"portfolioId\":1}"))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/api/admin/users/{id}/role-assignments", userId).session(admin).with(csrf())
                        .contentType("application/json").content("{\"roleKey\":\"COUNSEL\",\"scopeType\":\"GLOBAL\"}"))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/api/admin/users/{id}/role-assignments", userId(ADMIN_EMAIL)).session(admin).with(csrf())
                        .contentType("application/json").content("{\"roleKey\":\"EXEC_VIEWER\",\"scopeType\":\"GLOBAL\"}"))
                .andExpect(status().isBadRequest());

        String analystEmail = "analyst-" + suffix + "@example.invalid";
        AppUser analyst = users.saveAndFlush(new AppUser(analystEmail, encoder.encode("AnalystPassword#123"), "Analyst", "ACTIVE"));
        assignments.saveAndFlush(new UserRoleAssignment(analyst, roles.findByRoleKey("IP_ANALYST").orElseThrow(),
                "GLOBAL", users.findById(userId(ADMIN_EMAIL)).orElseThrow()));
        mvc.perform(get("/api/admin/users").session(login(analystEmail, "AnalystPassword#123")))
                .andExpect(status().isForbidden());

        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM audit_event WHERE entity_id=? AND action='USER_CREATED'", Integer.class, userId)).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM audit_event WHERE entity_id=? AND action IN ('USER_ENABLED','USER_DISABLED')", Integer.class, userId)).isEqualTo(2);

        MockHttpSession newAdmin = login(normalizedEmail, password);
        mvc.perform(patch("/api/admin/users/{id}/status", userId(ADMIN_EMAIL)).session(newAdmin).with(csrf())
                        .contentType("application/json").content("{\"status\":\"DISABLED\"}"))
                .andExpect(status().isOk());
        mvc.perform(delete("/api/admin/role-assignments/{id}", assignmentId(userId)).session(newAdmin).with(csrf()))
                .andExpect(status().isConflict());
    }

    private MockHttpSession login(String email, String password) throws Exception {
        MvcResult result = mvc.perform(post("/api/auth/login").with(csrf()).contentType("application/json")
                        .content("{\"email\":\"" + email + "\",\"password\":\"" + password + "\"}"))
                .andExpect(status().isOk()).andReturn();
        return (MockHttpSession) result.getRequest().getSession(false);
    }

    private long userId(String email) {
        return jdbc.queryForObject("SELECT user_id FROM app_user WHERE email=?", Long.class, email);
    }

    private long assignmentId(long userId) {
        return jdbc.queryForObject("SELECT a.assignment_id FROM user_role_assignment a JOIN role r ON r.role_id=a.role_id " +
                "WHERE a.user_id=? AND r.role_key='ADMIN' AND a.scope_type='GLOBAL'", Long.class, userId);
    }
}
