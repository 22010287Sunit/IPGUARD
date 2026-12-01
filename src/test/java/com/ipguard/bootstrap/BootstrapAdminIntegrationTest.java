package com.ipguard.bootstrap;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import static org.assertj.core.api.Assertions.assertThat;

@Testcontainers
@SpringBootTest
class BootstrapAdminIntegrationTest {

    private static final String ADMIN_EMAIL = "bootstrap-admin@example.invalid";
    private static final String ADMIN_PASSWORD = "test-only-bootstrap-password";

    @Container
    static final MySQLContainer<?> MYSQL = new MySQLContainer<>("mysql:8.4")
            .withDatabaseName("ipguard_bootstrap_test")
            .withUsername("ipguard_bootstrap_test_app")
            .withPassword("ipguard_bootstrap_test_password");

    @DynamicPropertySource
    static void configureTestProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", MYSQL::getJdbcUrl);
        registry.add("spring.datasource.username", MYSQL::getUsername);
        registry.add("spring.datasource.password", MYSQL::getPassword);
        registry.add("BOOTSTRAP_ADMIN_EMAIL", () -> ADMIN_EMAIL);
        registry.add("BOOTSTRAP_ADMIN_DISPLAY_NAME", () -> "Integration Test Administrator");
        registry.add("BOOTSTRAP_ADMIN_PASSWORD", () -> ADMIN_PASSWORD);
    }

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private BootstrapAdminRunner bootstrapAdminRunner;

    @Test
    void startupCreatesExactlyOneActiveGlobalAdminAndAuditEvent() {
        assertThat(count("app_user")).isEqualTo(1);
        assertThat(count("user_role_assignment")).isEqualTo(1);
        assertThat(count("audit_event")).isEqualTo(1);

        assertThat(jdbcTemplate.queryForObject(
                "SELECT account_status FROM app_user WHERE email = ?", String.class, ADMIN_EMAIL))
                .isEqualTo("ACTIVE");
        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM user_role_assignment ura " +
                        "JOIN app_user u ON u.user_id = ura.user_id " +
                        "JOIN role r ON r.role_id = ura.role_id " +
                        "WHERE u.email = ? AND r.role_key = 'ADMIN' " +
                        "AND ura.scope_type = 'GLOBAL' AND ura.portfolio_id IS NULL " +
                        "AND ura.matter_id IS NULL AND ura.granted_by_user_id = ura.user_id",
                Integer.class, ADMIN_EMAIL)).isEqualTo(1);
        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM audit_event WHERE actor_user_id IS NULL " +
                        "AND entity_type = 'app_user' " +
                        "AND action = 'BOOTSTRAP_ADMIN_CREATED'",
                Integer.class)).isEqualTo(1);
    }

    @Test
    void secondStartupDoesNotCreateAdditionalRows() throws Exception {
        long usersBefore = count("app_user");
        long assignmentsBefore = count("user_role_assignment");
        long auditsBefore = count("audit_event");

        bootstrapAdminRunner.run(new DefaultApplicationArguments());

        assertThat(count("app_user")).isEqualTo(usersBefore).isEqualTo(1);
        assertThat(count("user_role_assignment")).isEqualTo(assignmentsBefore).isEqualTo(1);
        assertThat(count("audit_event")).isEqualTo(auditsBefore).isEqualTo(1);
    }

    @Test
    void passwordIsStoredAsBcryptHash() {
        String storedHash = jdbcTemplate.queryForObject(
                "SELECT password_hash FROM app_user WHERE email = ?", String.class, ADMIN_EMAIL);

        assertThat(storedHash).isNotEqualTo(ADMIN_PASSWORD);
        assertThat(passwordEncoder.matches(ADMIN_PASSWORD, storedHash)).isTrue();
    }

    private long count(String tableName) {
        return jdbcTemplate.queryForObject("SELECT COUNT(*) FROM " + tableName, Long.class);
    }
}
