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

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@Testcontainers
@SpringBootTest
class GroupDV6MigrationIntegrationTest {
    @Container
    static final MySQLContainer<?> MYSQL = new MySQLContainer<>("mysql:8.4")
            .withDatabaseName("ipguard_group_d_test")
            .withUsername("ipguard_test_app")
            .withPassword("ipguard_test_password");

    private static final List<String> GROUP_D_TABLES = List.of(
            "counsel_firm", "legal_matter", "matter_product", "matter_patent", "matter_protection",
            "matter_participant", "matter_event", "task", "task_assignee", "deadline", "document",
            "document_version", "matter_document", "patent_document", "protection_document");

    @DynamicPropertySource
    static void configureDataSource(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", MYSQL::getJdbcUrl);
        registry.add("spring.datasource.username", MYSQL::getUsername);
        registry.add("spring.datasource.password", MYSQL::getPassword);
    }

    @Autowired JdbcTemplate jdbc;

    @Test
    void appliesThroughV6AndCreatesEveryGroupDTable() {
        assertThat(jdbc.queryForList("SELECT version FROM flyway_schema_history WHERE success=TRUE ORDER BY installed_rank", Integer.class))
                .containsExactly(1, 2, 3, 4, 5, 6);
        assertThat(jdbc.queryForList("SELECT table_name FROM information_schema.tables WHERE table_schema=DATABASE() " +
                "AND table_name IN (" + GROUP_D_TABLES.stream().map(name -> "'" + name + "'").reduce((a, b) -> a + "," + b).orElse("") + ")", String.class))
                .containsExactlyInAnyOrderElementsOf(GROUP_D_TABLES);
    }

    @Test
    void deferredMatterGrantForeignKeyRejectsMissingMatterAndAcceptsExistingMatter() {
        String suffix = UUID.randomUUID().toString();
        long user = insertUser(suffix);
        long role = jdbc.queryForObject("SELECT role_id FROM role ORDER BY role_id LIMIT 1", Long.class);
        assertThatThrownBy(() -> insertMatterGrant(user, role, user, Long.MAX_VALUE))
                .isInstanceOf(RuntimeException.class);
        long matter = insertMatter(user, "GRANT-" + suffix);
        insertMatterGrant(user, role, user, matter);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM user_role_assignment WHERE user_id=? AND matter_id=?", Integer.class, user, matter))
                .isEqualTo(1);
    }

    @Test
    void groupDChecksRejectInvalidContextsDatesAndValues() {
        String suffix = UUID.randomUUID().toString();
        long user = insertUser(suffix);
        long matter = insertMatter(user, "CHECK-" + suffix);
        long firm = insertFirm(suffix);

        assertThatThrownBy(() -> jdbc.update("INSERT INTO task (title,status,priority,created_by_user_id) VALUES ('x','OPEN','LOW',?)", user))
                .isInstanceOf(RuntimeException.class).hasMessageContaining("chk_task_context");
        assertThatThrownBy(() -> insertTask(matter, user, "INVALID_STATUS", "LOW"))
                .isInstanceOf(RuntimeException.class).hasMessageContaining("chk_task_status");
        assertThatThrownBy(() -> insertTask(matter, user, "OPEN", "URGENT"))
                .isInstanceOf(RuntimeException.class).hasMessageContaining("chk_task_priority");

        assertThatThrownBy(() -> jdbc.update("INSERT INTO deadline (deadline_kind,origin,due_date,status,verification_state,recorded_by_user_id) " +
                "VALUES ('FILING','INTERNAL','2030-01-01','OPEN','UNVERIFIED',?)", user))
                .isInstanceOf(RuntimeException.class).hasMessageContaining("chk_deadline_context");
        long task = insertTask(matter, user, "OPEN", "MEDIUM");
        assertThatThrownBy(() -> insertDeadline(task, user, "INVALID", "INTERNAL", "UNVERIFIED", null))
                .isInstanceOf(RuntimeException.class).hasMessageContaining("chk_deadline_status");
        assertThatThrownBy(() -> insertDeadline(task, user, "OPEN", "INVALID", "UNVERIFIED", null))
                .isInstanceOf(RuntimeException.class).hasMessageContaining("chk_deadline_origin");
        assertThatThrownBy(() -> insertDeadline(task, user, "OPEN", "INTERNAL", "INVALID", null))
                .isInstanceOf(RuntimeException.class).hasMessageContaining("chk_deadline_verification_state");

        assertThatThrownBy(() -> insertParticipant(matter, user, firm, "2030-01-01", "2030-01-02"))
                .isInstanceOf(RuntimeException.class).hasMessageContaining("chk_matter_participant_exactly_one_party");
        assertThatThrownBy(() -> insertParticipant(matter, null, null, "2030-01-01", null))
                .isInstanceOf(RuntimeException.class).hasMessageContaining("chk_matter_participant_exactly_one_party");
        assertThatThrownBy(() -> insertParticipant(matter, user, null, "2030-01-02", "2030-01-01"))
                .isInstanceOf(RuntimeException.class).hasMessageContaining("chk_matter_participant_valid_dates");

        assertThatThrownBy(() -> insertMatterWithType(user, "BAD-TYPE-" + suffix, "INVALID", "OPEN"))
                .isInstanceOf(RuntimeException.class).hasMessageContaining("chk_legal_matter_type");
        assertThatThrownBy(() -> insertMatterWithType(user, "BAD-STATUS-" + suffix, "OTHER", "INVALID"))
                .isInstanceOf(RuntimeException.class).hasMessageContaining("chk_legal_matter_status");
        assertThatThrownBy(() -> insertFirmWithStatus(suffix, "INVALID"))
                .isInstanceOf(RuntimeException.class).hasMessageContaining("chk_counsel_firm_status");
        assertThatThrownBy(() -> jdbc.update("INSERT INTO task_assignee (task_id,user_id,assignment_status) VALUES (?,?,?)", task, user, "INVALID"))
                .isInstanceOf(RuntimeException.class).hasMessageContaining("chk_task_assignee_status");
    }

    @Test
    void deadlineSupersessionAndDocumentVersionAreUnique() {
        String suffix = UUID.randomUUID().toString();
        long user = insertUser(suffix);
        long matter = insertMatter(user, "UNIQUE-" + suffix);
        long task = insertTask(matter, user, "OPEN", "MEDIUM");
        long original = insertDeadline(task, user, "OPEN", "INTERNAL", "UNVERIFIED", null);
        insertDeadline(task, user, "OPEN", "INTERNAL", "UNVERIFIED", original);
        assertThatThrownBy(() -> insertDeadline(task, user, "OPEN", "INTERNAL", "UNVERIFIED", original))
                .isInstanceOf(RuntimeException.class).hasMessageContaining("uq_deadline_superseded_deadline");

        long document = insertDocument(user, suffix);
        insertDocumentVersion(document, user, 1, 0);
        assertThatThrownBy(() -> insertDocumentVersion(document, user, 1, 0))
                .isInstanceOf(RuntimeException.class).hasMessageContaining("uq_document_version_number");
        assertThatThrownBy(() -> insertDocumentVersion(document, user, 0, 0))
                .isInstanceOf(RuntimeException.class).hasMessageContaining("chk_document_version_values");
        assertThatThrownBy(() -> insertDocumentVersion(document, user, 2, -1))
                .isInstanceOf(RuntimeException.class).hasMessageContaining("chk_document_version_values");
    }

    @Test
    void taskAssigneesCascadeAndMatterLinksRestrictDeletion() {
        String suffix = UUID.randomUUID().toString();
        long user = insertUser(suffix);
        long matter = insertMatter(user, "DELETE-" + suffix);
        long task = insertTask(matter, user, "OPEN", "MEDIUM");
        jdbc.update("INSERT INTO task_assignee (task_id,user_id,assignment_status) VALUES (?,?,'ACTIVE')", task, user);
        jdbc.update("DELETE FROM task WHERE task_id=?", task);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM task_assignee WHERE task_id=?", Integer.class, task)).isZero();

        long product = insertProduct(user, suffix);
        jdbc.update("INSERT INTO matter_product (matter_id,product_id) VALUES (?,?)", matter, product);
        assertThatThrownBy(() -> jdbc.update("DELETE FROM legal_matter WHERE matter_id=?", matter))
                .isInstanceOf(RuntimeException.class).hasMessageContaining("fk_matter_product_matter");
    }

    private long insertUser(String suffix) {
        String email = "groupd-" + suffix + "@example.invalid";
        jdbc.update("INSERT INTO app_user (email,password_hash,display_name,account_status) VALUES (?, 'test','Test','ACTIVE')", email);
        return jdbc.queryForObject("SELECT user_id FROM app_user WHERE email=?", Long.class, email);
    }

    private long insertMatter(long owner, String number) {
        return insertMatterWithType(owner, number, "OTHER", "OPEN");
    }

    private long insertMatterWithType(long owner, String number, String type, String status) {
        jdbc.update("INSERT INTO legal_matter (matter_number,title,matter_type,status,owner_user_id,confidentiality_classification,opened_on) " +
                "VALUES (?, 'Test matter', ?, ?, ?, 'INTERNAL', '2025-01-01')", number, type, status, owner);
        return jdbc.queryForObject("SELECT matter_id FROM legal_matter WHERE matter_number=?", Long.class, number);
    }

    private long insertFirm(String suffix) { return insertFirmWithStatus(suffix, "ACTIVE"); }

    private long insertFirmWithStatus(String suffix, String status) {
        String name = "Firm " + suffix;
        jdbc.update("INSERT INTO counsel_firm (name,status) VALUES (?,?)", name, status);
        return jdbc.queryForObject("SELECT counsel_firm_id FROM counsel_firm WHERE name=?", Long.class, name);
    }

    private long insertTask(long matter, long user, String status, String priority) {
        jdbc.update("INSERT INTO task (matter_id,title,status,priority,created_by_user_id) VALUES (?, 'Test task', ?, ?, ?)", matter, status, priority, user);
        return jdbc.queryForObject("SELECT task_id FROM task WHERE matter_id=? ORDER BY task_id DESC LIMIT 1", Long.class, matter);
    }

    private long insertDeadline(long task, long user, String status, String origin, String verification, Long supersedes) {
        jdbc.update("INSERT INTO deadline (task_id,deadline_kind,origin,due_date,status,verification_state,recorded_by_user_id,superseded_deadline_id) " +
                "VALUES (?, 'FILING', '" + origin + "', '2030-01-01', '" + status + "', '" + verification + "', ?, ?)", task, user, supersedes);
        return jdbc.queryForObject("SELECT deadline_id FROM deadline WHERE task_id=? ORDER BY deadline_id DESC LIMIT 1", Long.class, task);
    }

    private void insertParticipant(long matter, Long user, Long firm, String validFrom, String validTo) {
        jdbc.update("INSERT INTO matter_participant (matter_id,user_id,firm_id,participant_role,valid_from,valid_to) VALUES (?,?,?,'COUNSEL',?,?)",
                matter, user, firm, validFrom, validTo);
    }

    private void insertMatterGrant(long user, long role, long grantor, long matter) {
        jdbc.update("INSERT INTO user_role_assignment (user_id,role_id,scope_type,matter_id,granted_by_user_id) VALUES (?,?,'MATTER',?,?)",
                user, role, matter, grantor);
    }

    private long insertProduct(long user, String suffix) {
        String code = "GROUPD-" + suffix;
        jdbc.update("INSERT INTO product (product_code,name,status,created_by_user_id) VALUES (?, 'Test product','ACTIVE',?)", code, user);
        return jdbc.queryForObject("SELECT product_id FROM product WHERE product_code=?", Long.class, code);
    }

    private long insertDocument(long user, String suffix) {
        jdbc.update("INSERT INTO document (title,document_type,confidentiality_classification,status,created_by_user_id) " +
                "VALUES (?, 'OTHER','INTERNAL','ACTIVE',?)", "Document " + suffix, user);
        return jdbc.queryForObject("SELECT document_id FROM document WHERE title=?", Long.class, "Document " + suffix);
    }

    private void insertDocumentVersion(long document, long user, int version, long sizeBytes) {
        jdbc.update("INSERT INTO document_version (document_id,version_number,storage_path,filename,media_type,size_bytes,sha256,uploaded_by_user_id,uploaded_at) " +
                "VALUES (?,?,'/storage/test','test.pdf','application/pdf',?,REPEAT('a',64),?,CURRENT_TIMESTAMP(6))", document, version, sizeBytes, user);
    }
}
