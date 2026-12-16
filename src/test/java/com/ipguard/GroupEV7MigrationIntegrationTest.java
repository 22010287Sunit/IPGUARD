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

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@Testcontainers
@SpringBootTest
class GroupEV7MigrationIntegrationTest {
    @Container
    static final MySQLContainer<?> MYSQL = new MySQLContainer<>("mysql:8.4")
            .withDatabaseName("ipguard_group_e_test")
            .withUsername("ipguard_test_app")
            .withPassword("ipguard_test_password");

    @DynamicPropertySource
    static void configureDataSource(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", MYSQL::getJdbcUrl);
        registry.add("spring.datasource.username", MYSQL::getUsername);
        registry.add("spring.datasource.password", MYSQL::getPassword);
    }

    @Autowired JdbcTemplate jdbc;

    @Test
    void appliesThroughV7AndCreatesAllGroupETables() {
        assertThat(jdbc.queryForList("SELECT version FROM flyway_schema_history WHERE success=TRUE ORDER BY installed_rank", Integer.class))
                .startsWith(1, 2, 3, 4, 5, 6, 7);
        assertThat(jdbc.queryForList("SELECT table_name FROM information_schema.tables WHERE table_schema=DATABASE() " +
                "AND table_name IN ('approval_request','approval_action','notification') ORDER BY table_name", String.class))
                .containsExactly("approval_action", "approval_request", "notification");
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM information_schema.tables WHERE table_schema=DATABASE()", Integer.class))
                .isEqualTo(44);
    }

    @Test
    void approvalRequestRequiresExactlyOneValidTargetAndStatus() {
        String suffix = UUID.randomUUID().toString();
        long user = insertUser(suffix);
        long matter = insertMatter(user, suffix);
        long task = insertTask(matter, user);
        long patentObservation = insertPatentStatusObservation(user, suffix);
        long protectionObservation = insertProtectionObservation(user, suffix);

        assertThatThrownBy(() -> insertApprovalRequest(user, null, null, null, null, "PENDING"))
                .isInstanceOf(RuntimeException.class).hasMessageContaining("chk_approval_request_exactly_one_target");
        assertThatThrownBy(() -> insertApprovalRequest(user, matter, task, null, null, "PENDING"))
                .isInstanceOf(RuntimeException.class).hasMessageContaining("chk_approval_request_exactly_one_target");

        long matterApproval = insertApprovalRequest(user, matter, null, null, null, "PENDING");
        long taskApproval = insertApprovalRequest(user, null, task, null, null, "PENDING");
        long patentApproval = insertApprovalRequest(user, null, null, patentObservation, null, "PENDING");
        long protectionApproval = insertApprovalRequest(user, null, null, null, protectionObservation, "PENDING");
        assertThat(jdbc.queryForList("SELECT approval_request_id FROM approval_request WHERE approval_request_id IN (?,?,?,?)",
                Long.class, matterApproval, taskApproval, patentApproval, protectionApproval)).hasSize(4);

        assertThatThrownBy(() -> insertApprovalRequest(user, matter, null, null, null, "INVALID"))
                .isInstanceOf(RuntimeException.class).hasMessageContaining("chk_approval_request_status");
    }

    @Test
    void approvalActionsEnforceUniqueStepsReviewersAndValues() {
        String suffix = UUID.randomUUID().toString();
        long requester = insertUser("requester-" + suffix);
        long reviewer = insertUser("reviewer-" + suffix);
        long matter = insertMatter(requester, suffix);
        long request = insertApprovalRequest(requester, matter, null, null, null, "PENDING");

        insertAction(request, reviewer, 1, "PENDING");
        assertThatThrownBy(() -> insertAction(request, requester, 1, "PENDING"))
                .isInstanceOf(RuntimeException.class).hasMessageContaining("uq_approval_action_request_step");
        assertThatThrownBy(() -> insertAction(request, reviewer, 2, "PENDING"))
                .isInstanceOf(RuntimeException.class).hasMessageContaining("uq_approval_action_request_reviewer");
        assertThatThrownBy(() -> insertAction(request, requester, 0, "PENDING"))
                .isInstanceOf(RuntimeException.class).hasMessageContaining("chk_approval_action_step_number");
        assertThatThrownBy(() -> insertAction(request, requester, 3, "INVALID"))
                .isInstanceOf(RuntimeException.class).hasMessageContaining("chk_approval_action_decision");
    }

    @Test
    void notificationsAllowZeroOrOneTargetAndValidateDeliveryState() {
        String suffix = UUID.randomUUID().toString();
        long user = insertUser(suffix);
        long matter = insertMatter(user, suffix);
        long task = insertTask(matter, user);
        long deadline = insertDeadline(task, user);
        long request = insertApprovalRequest(user, matter, null, null, null, "PENDING");

        assertThatThrownBy(() -> insertNotification(user, task, deadline, null, "PENDING"))
                .isInstanceOf(RuntimeException.class).hasMessageContaining("chk_notification_at_most_one_target");
        long noTargetNotification = insertNotification(user, null, null, null, "PENDING");
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM notification WHERE notification_id=?", Integer.class, noTargetNotification))
                .isEqualTo(1);
        assertThatThrownBy(() -> insertNotification(user, null, null, request, "INVALID"))
                .isInstanceOf(RuntimeException.class).hasMessageContaining("chk_notification_delivery_state");
    }

    @Test
    void restrictsDeletionOfTasksMattersAndRequestsReferencedByApprovalsOrNotifications() {
        String suffix = UUID.randomUUID().toString();
        long user = insertUser(suffix);
        long matter = insertMatter(user, suffix);
        long task = insertTask(matter, user);
        long taskRequest = insertApprovalRequest(user, null, task, null, null, "PENDING");
        insertNotification(user, task, null, null, "PENDING");
        assertThatThrownBy(() -> jdbc.update("DELETE FROM task WHERE task_id=?", task))
                .isInstanceOf(RuntimeException.class);

        long matterOnly = insertMatter(user, suffix + "-approval");
        insertApprovalRequest(user, matterOnly, null, null, null, "PENDING");
        assertThatThrownBy(() -> jdbc.update("DELETE FROM legal_matter WHERE matter_id=?", matterOnly))
                .isInstanceOf(RuntimeException.class);

        long notification = insertNotification(user, null, null, taskRequest, "PENDING");
        assertThat(notification).isPositive();
        assertThatThrownBy(() -> jdbc.update("DELETE FROM approval_request WHERE approval_request_id=?", taskRequest))
                .isInstanceOf(RuntimeException.class);
    }

    private long insertUser(String suffix) {
        String email = "groupe-" + suffix + "@example.invalid";
        jdbc.update("INSERT INTO app_user (email,password_hash,display_name,account_status) VALUES (?, 'test','Test','ACTIVE')", email);
        return jdbc.queryForObject("SELECT user_id FROM app_user WHERE email=?", Long.class, email);
    }

    private long insertMatter(long owner, String suffix) {
        String number = "EV7-" + suffix;
        jdbc.update("INSERT INTO legal_matter (matter_number,title,matter_type,status,owner_user_id,confidentiality_classification,opened_on) " +
                "VALUES (?, 'Test matter', 'OTHER', 'OPEN', ?, 'INTERNAL', '2025-01-01')", number, owner);
        return jdbc.queryForObject("SELECT matter_id FROM legal_matter WHERE matter_number=?", Long.class, number);
    }

    private long insertTask(long matter, long user) {
        jdbc.update("INSERT INTO task (matter_id,title,status,priority,created_by_user_id) VALUES (?, 'Test task','OPEN','MEDIUM',?)", matter, user);
        return jdbc.queryForObject("SELECT task_id FROM task WHERE matter_id=? ORDER BY task_id DESC LIMIT 1", Long.class, matter);
    }

    private long insertPatentStatusObservation(long user, String suffix) {
        long jurisdiction = jdbc.queryForObject("SELECT jurisdiction_id FROM jurisdiction WHERE code='US'", Long.class);
        String identifier = "EV7-" + suffix;
        jdbc.update("INSERT INTO patent_record (jurisdiction_id,record_kind,normalized_identifier,identifier_display,created_by_user_id) " +
                "VALUES (?,'APPLICATION',?,?,?)", jurisdiction, identifier, identifier, user);
        long patent = jdbc.queryForObject("SELECT patent_id FROM patent_record WHERE normalized_identifier=?", Long.class, identifier);
        jdbc.update("INSERT INTO patent_status_observation (patent_id,raw_status,observed_at,recorded_at,recorded_by_user_id,verification_state) " +
                "VALUES (?,'PENDING',CURRENT_TIMESTAMP(6),CURRENT_TIMESTAMP(6),?,'UNVERIFIED')", patent, user);
        return jdbc.queryForObject("SELECT status_observation_id FROM patent_status_observation WHERE patent_id=?", Long.class, patent);
    }

    private long insertProtectionObservation(long user, String suffix) {
        long jurisdiction = jdbc.queryForObject("SELECT jurisdiction_id FROM jurisdiction WHERE code='US'", Long.class);
        long type = jdbc.queryForObject("SELECT protection_type_id FROM protection_type WHERE code='US_REGULATORY_EXCLUSIVITY'", Long.class);
        jdbc.update("INSERT INTO protection_record (jurisdiction_id,protection_type_id,external_identifier) VALUES (?,?,?)", jurisdiction, type, suffix);
        long record = jdbc.queryForObject("SELECT protection_record_id FROM protection_record WHERE external_identifier=?", Long.class, suffix);
        jdbc.update("INSERT INTO protection_observation (protection_record_id,reported_status,observed_at,recorded_at,recorded_by_user_id,verification_state) " +
                "VALUES (?,'PENDING',CURRENT_TIMESTAMP(6),CURRENT_TIMESTAMP(6),?,'UNVERIFIED')", record, user);
        return jdbc.queryForObject("SELECT protection_observation_id FROM protection_observation WHERE protection_record_id=?", Long.class, record);
    }

    private long insertApprovalRequest(long user, Long matter, Long task, Long patentObservation, Long protectionObservation, String status) {
        jdbc.update("INSERT INTO approval_request (matter_id,task_id,patent_status_observation_id,protection_observation_id,approval_type,status,requested_by_user_id,requested_at) " +
                "VALUES (?,?,?,?, 'REVIEW', ?, ?, CURRENT_TIMESTAMP(6))", matter, task, patentObservation, protectionObservation, status, user);
        return jdbc.queryForObject("SELECT approval_request_id FROM approval_request WHERE requested_by_user_id=? ORDER BY approval_request_id DESC LIMIT 1", Long.class, user);
    }

    private void insertAction(long request, long reviewer, int step, String decision) {
        jdbc.update("INSERT INTO approval_action (approval_request_id,reviewer_user_id,step_number,decision) VALUES (?,?,?,?)",
                request, reviewer, step, decision);
    }

    private long insertDeadline(long task, long user) {
        jdbc.update("INSERT INTO deadline (task_id,deadline_kind,origin,due_date,status,verification_state,recorded_by_user_id) " +
                "VALUES (?,'FILING','INTERNAL','2030-01-01','OPEN','UNVERIFIED',?)", task, user);
        return jdbc.queryForObject("SELECT deadline_id FROM deadline WHERE task_id=? ORDER BY deadline_id DESC LIMIT 1", Long.class, task);
    }

    private long insertNotification(long recipient, Long task, Long deadline, Long request, String deliveryState) {
        jdbc.update("INSERT INTO notification (recipient_user_id,task_id,deadline_id,approval_request_id,notification_type,delivery_state) " +
                "VALUES (?,?,?,?,'TASK_UPDATE',?)", recipient, task, deadline, request, deliveryState);
        return jdbc.queryForObject("SELECT notification_id FROM notification WHERE recipient_user_id=? ORDER BY notification_id DESC LIMIT 1", Long.class, recipient);
    }
}
