package com.ipguard;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@Testcontainers
@SpringBootTest
class GroupAV1MigrationIntegrationTest {

    @Container
    static final MySQLContainer<?> MYSQL = new MySQLContainer<>("mysql:8.4")
            .withDatabaseName("ipguard_test")
            .withUsername("ipguard_test_app")
            .withPassword("ipguard_test_password");

    @DynamicPropertySource
    static void configureDataSource(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", MYSQL::getJdbcUrl);
        registry.add("spring.datasource.username", MYSQL::getUsername);
        registry.add("spring.datasource.password", MYSQL::getPassword);
    }

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void flywayCreatesAllGroupATablesAndExpectedSeeds() {
        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM information_schema.tables " +
                        "WHERE table_schema = DATABASE() AND table_name IN " +
                        "('app_user', 'role', 'permission', 'role_permission', " +
                        "'user_role_assignment', 'audit_event', 'portfolio')",
                Integer.class)).isEqualTo(7);

        assertThat(rowCount("role")).isEqualTo(6);
        assertThat(rowCount("permission")).isEqualTo(6);
        assertThat(rowCount("role_permission")).isEqualTo(21);

        assertThat(jdbcTemplate.queryForList(
                "SELECT p.permission_key " +
                        "FROM role_permission rp " +
                        "JOIN role r ON r.role_id = rp.role_id " +
                        "JOIN permission p ON p.permission_id = rp.permission_id " +
                        "WHERE r.role_key = 'EXEC_VIEWER'",
                String.class)).containsExactly("READ");
    }

    @Test
    void portfolioScopedAssignmentRequiresPortfolioId() {
        long userId = insertUser("portfolio-scope-test@example.invalid");
        long adminRoleId = jdbcTemplate.queryForObject(
                "SELECT role_id FROM role WHERE role_key = 'ADMIN'", Long.class);

        assertThatThrownBy(() -> jdbcTemplate.update(
                "INSERT INTO user_role_assignment " +
                        "(user_id, role_id, portfolio_id, matter_id, scope_type, granted_by_user_id) " +
                        "VALUES (?, ?, NULL, NULL, 'PORTFOLIO', ?)",
                userId, adminRoleId, userId))
                .isInstanceOf(RuntimeException.class);
    }

    private int rowCount(String tableName) {
        return jdbcTemplate.queryForObject("SELECT COUNT(*) FROM " + tableName, Integer.class);
    }

    private long insertUser(String email) {
        jdbcTemplate.update(
                "INSERT INTO app_user " +
                        "(email, password_hash, display_name, account_status) " +
                        "VALUES (?, ?, ?, 'ACTIVE')",
                email, "test-only-hash", "Portfolio scope test");

        return jdbcTemplate.queryForObject(
                "SELECT user_id FROM app_user WHERE email = ?", Long.class, email);
    }
}
