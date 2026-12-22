package com.ipguard.matter;

import com.ipguard.product.service.AuditEventWriter;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.doAnswer;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@Testcontainers
@SpringBootTest
@AutoConfigureMockMvc
class MatterScopeRestIntegrationTest {
    private static final String ADMIN_EMAIL = "matter-test-admin@example.invalid";
    private static final String ADMIN_PASSWORD = "matter-test-admin-password";
    @Container static final MySQLContainer<?> MYSQL = new MySQLContainer<>("mysql:8.4")
            .withDatabaseName("ipguard_matter_test").withUsername("matter_test").withPassword("matter_test");
    @DynamicPropertySource static void database(DynamicPropertyRegistry properties) {
        properties.add("spring.datasource.url", MYSQL::getJdbcUrl);
        properties.add("spring.datasource.username", MYSQL::getUsername);
        properties.add("spring.datasource.password", MYSQL::getPassword);
        properties.add("BOOTSTRAP_ADMIN_EMAIL", () -> ADMIN_EMAIL);
        properties.add("BOOTSTRAP_ADMIN_DISPLAY_NAME", () -> "Matter Test Admin");
        properties.add("BOOTSTRAP_ADMIN_PASSWORD", () -> ADMIN_PASSWORD);
    }
    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;
    @Autowired PasswordEncoder encoder;
    @MockitoSpyBean AuditEventWriter auditWriter;

    @Test
    void matterUnionNoImplicitOwnerAccessAndExistenceProtection() throws Exception {
        long admin = userId(ADMIN_EMAIL), matterA = matter("scope-a", admin), matterB = matter("scope-b", admin);
        long counsel = user("no-grant", "COUNSEL", null, null);
        MockHttpSession noGrant = login(email(counsel));
        mvc.perform(get("/api/matters").session(noGrant)).andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(0)).andExpect(jsonPath("$.content.length()").value(0));
        MvcResult inaccessible = mvc.perform(get("/api/matters/{id}", matterA).session(noGrant))
                .andExpect(status().isForbidden()).andReturn();
        MvcResult missing = mvc.perform(get("/api/matters/{id}", Long.MAX_VALUE).session(noGrant))
                .andExpect(status().isForbidden()).andReturn();
        assertThat(inaccessible.getResponse().getContentAsString()).isEqualTo(missing.getResponse().getContentAsString());
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM audit_event WHERE action='ACCESS_DENIED' " +
                "AND entity_type='LEGAL_MATTER' AND entity_id=? AND actor_user_id=?", Integer.class, matterA, counsel)).isEqualTo(1);

        assignment(counsel, "COUNSEL", "MATTER", null, matterA, null);
        MockHttpSession scoped = login(email(counsel));
        mvc.perform(get("/api/matters/{id}", matterA).session(scoped)).andExpect(status().isOk());
        mvc.perform(get("/api/matters/{id}", matterB).session(scoped)).andExpect(status().isForbidden());
        mvc.perform(get("/api/matters?page=0&size=1").session(scoped)).andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1)).andExpect(jsonPath("$.totalPages").value(1));
        long ownerWithoutGrant = user("implicit-owner", null, null, null);
        long ownerMatter = matter("no-implicit-owner", ownerWithoutGrant);
        mvc.perform(get("/api/matters/{id}", ownerMatter).session(login(email(ownerWithoutGrant))))
                .andExpect(status().isForbidden());
        long expired = user("expired", "COUNSEL", null, null);
        long expiredGrant = assignment(expired, "COUNSEL", "MATTER", null, matterA, null);
        jdbc.update("UPDATE user_role_assignment SET expires_at=DATE_SUB(UTC_TIMESTAMP(6), INTERVAL 1 HOUR) WHERE assignment_id=?", expiredGrant);
        mvc.perform(get("/api/matters/{id}", matterA).session(login(email(expired)))).andExpect(status().isForbidden());
        mvc.perform(get("/api/matters/{id}", matterA).session(adminSession())).andExpect(status().isOk());
    }

    @Test
    void portfolioGrantRequiresMatterProductOrPatentLinkAndFiltersPaginationInSql() throws Exception {
        long admin = userId(ADMIN_EMAIL), portfolio = portfolio(admin), linked = matter("portfolio-linked", admin);
        long unlinked = matter("portfolio-unlinked", admin), analyst = user("portfolio-scope", "IP_ANALYST", portfolio, null);
        long product = product(admin);
        jdbc.update("INSERT INTO portfolio_product(portfolio_id,product_id,added_by_user_id) VALUES (?,?,?)", portfolio, product, admin);
        jdbc.update("INSERT INTO matter_product(matter_id,product_id,added_by_user_id) VALUES (?,?,?)", linked, product, admin);
        MockHttpSession session = login(email(analyst));
        mvc.perform(get("/api/matters/{id}", linked).session(session)).andExpect(status().isOk());
        mvc.perform(get("/api/matters/{id}", unlinked).session(session)).andExpect(status().isForbidden());
        mvc.perform(get("/api/matters?page=0&size=1").session(session)).andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1)).andExpect(jsonPath("$.content.length()").value(1))
                .andExpect(jsonPath("$.content[0].id").value(linked));
        mvc.perform(get("/api/matters?page=1&size=1").session(session)).andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1)).andExpect(jsonPath("$.content.length()").value(0));
    }

    @Test
    void matterCreationRequiresGlobalPermissionAndActiveOwner() throws Exception {
        long admin = userId(ADMIN_EMAIL), counsel = user("matter-creator", "COUNSEL", null, null);
        mvc.perform(post("/api/matters").session(login(email(counsel))).with(csrf()).contentType("application/json")
                        .content(matterJson("forbidden-create", admin)))
                .andExpect(status().isForbidden());
        mvc.perform(post("/api/matters").session(adminSession()).with(csrf()).contentType("application/json")
                        .content(matterJson("inactive-owner", disabledUser())))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("INACTIVE_MATTER_OWNER"));
        mvc.perform(post("/api/matters").session(adminSession()).with(csrf()).contentType("application/json")
                        .content(matterJson("created-matter", admin)))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.status").value("OPEN"));
    }

    @Test
    void matterProductLinksAreListedAndAudited() throws Exception {
        long admin = userId(ADMIN_EMAIL), matterId = matter("matter-link", admin), productId = product(admin),
                patentId = patent(admin), protectionId = protection();
        MockHttpSession session = adminSession();
        mvc.perform(post("/api/matters/{id}/products/{productId}", matterId, productId).session(session).with(csrf())
                        .contentType("application/json").content("{\"relationshipNote\":\"case context\"}"))
                .andExpect(status().isCreated());
        mvc.perform(get("/api/matters/{id}/products", matterId).session(session)).andExpect(status().isOk())
                .andExpect(jsonPath("$[0].productId").value(productId))
                .andExpect(jsonPath("$[0].relationshipNote").value("case context"));
        mvc.perform(post("/api/matters/{id}/patents/{patentId}", matterId, patentId).session(session).with(csrf()))
                .andExpect(status().isCreated());
        mvc.perform(get("/api/matters/{id}/patents", matterId).session(session)).andExpect(status().isOk())
                .andExpect(jsonPath("$[0].patentId").value(patentId));
        mvc.perform(post("/api/matters/{id}/protections/{protectionId}", matterId, protectionId).session(session).with(csrf()))
                .andExpect(status().isCreated());
        mvc.perform(get("/api/matters/{id}/protections", matterId).session(session)).andExpect(status().isOk())
                .andExpect(jsonPath("$[0].protectionRecordId").value(protectionId));
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM audit_event WHERE entity_type='MATTER_PRODUCT' " +
                "AND entity_id=? AND action='MATTER_PRODUCT_LINKED' AND actor_user_id=?", Integer.class, matterId, admin)).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM audit_event WHERE entity_id=? " +
                "AND action IN ('MATTER_PATENT_LINKED','MATTER_PROTECTION_LINKED') AND actor_user_id=?", Integer.class, matterId, admin)).isEqualTo(2);
    }

    @Test
    void matterTransitionsValidateTerminalStateSetClosedDateAndAudit() throws Exception {
        long admin = userId(ADMIN_EMAIL), id = matter("matter-state", admin);
        MockHttpSession session = adminSession();
        transition("/api/matters/" + id + "/transition", session, "ON_HOLD").andExpect(status().isOk());
        transition("/api/matters/" + id + "/transition", session, "OPEN").andExpect(status().isOk());
        transition("/api/matters/" + id + "/transition", session, "CLOSED").andExpect(status().isOk())
                .andExpect(jsonPath("$.closedOn").isNotEmpty());
        transition("/api/matters/" + id + "/transition", session, "OPEN").andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("INVALID_MATTER_TRANSITION"));
        long holdClose = matter("matter-hold-close", admin);
        transition("/api/matters/" + holdClose + "/transition", session, "ON_HOLD").andExpect(status().isOk());
        transition("/api/matters/" + holdClose + "/transition", session, "CLOSED").andExpect(status().isOk())
                .andExpect(jsonPath("$.closedOn").isNotEmpty());
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM audit_event WHERE entity_type='LEGAL_MATTER' " +
                "AND entity_id=? AND action='LEGAL_MATTER_STATUS_CHANGED'", Integer.class, id)).isEqualTo(3);
    }

    @Test
    void adminMatterGrantIsAuditedAndRevocationRemovesAccessImmediately() throws Exception {
        long admin = userId(ADMIN_EMAIL), matterId = matter("admin-grant", admin), counsel = user("grantee", null, null, null);
        String missingMatter = "{\"roleKey\":\"COUNSEL\",\"scopeType\":\"MATTER\",\"matterId\":" + Long.MAX_VALUE + "}";
        mvc.perform(post("/api/admin/users/{userId}/role-assignments", counsel).session(adminSession()).with(csrf())
                        .contentType("application/json").content(missingMatter)).andExpect(status().isNotFound());
        String mixedScope = "{\"roleKey\":\"COUNSEL\",\"scopeType\":\"MATTER\",\"matterId\":" + matterId +
                ",\"portfolioId\":1}";
        mvc.perform(post("/api/admin/users/{userId}/role-assignments", counsel).session(adminSession()).with(csrf())
                        .contentType("application/json").content(mixedScope)).andExpect(status().isBadRequest());
        String body = "{\"roleKey\":\"COUNSEL\",\"scopeType\":\"MATTER\",\"matterId\":" + matterId + "}";
        MvcResult created = mvc.perform(post("/api/admin/users/{userId}/role-assignments", counsel).session(adminSession()).with(csrf())
                        .contentType("application/json").content(body)).andExpect(status().isCreated()).andReturn();
        long assignmentId = readLong(created, "$.assignmentId");
        MockHttpSession grantee = login(email(counsel));
        mvc.perform(get("/api/matters/{id}", matterId).session(grantee)).andExpect(status().isOk());
        mvc.perform(delete("/api/admin/role-assignments/{id}", assignmentId).session(adminSession()).with(csrf()))
                .andExpect(status().isNoContent());
        mvc.perform(get("/api/matters/{id}", matterId).session(grantee)).andExpect(status().isForbidden());
        String invalidAdmin = "{\"roleKey\":\"ADMIN\",\"scopeType\":\"MATTER\",\"matterId\":" + matterId + "}";
        String invalidViewer = "{\"roleKey\":\"EXEC_VIEWER\",\"scopeType\":\"MATTER\",\"matterId\":" + matterId + "}";
        mvc.perform(post("/api/admin/users/{userId}/role-assignments", counsel).session(adminSession()).with(csrf())
                        .contentType("application/json").content(invalidAdmin)).andExpect(status().isBadRequest());
        mvc.perform(post("/api/admin/users/{userId}/role-assignments", counsel).session(adminSession()).with(csrf())
                        .contentType("application/json").content(invalidViewer)).andExpect(status().isBadRequest());
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM audit_event WHERE entity_type='USER_ROLE_ASSIGNMENT' " +
                "AND entity_id=? AND action='ROLE_ASSIGNMENT_CREATED' AND actor_user_id=?", Integer.class, assignmentId, admin)).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM audit_event WHERE entity_type='USER_ROLE_ASSIGNMENT' " +
                "AND entity_id=? AND action='ROLE_ASSIGNMENT_REVOKED' AND actor_user_id=?", Integer.class, assignmentId, admin)).isEqualTo(1);
    }

    @Test
    void counselCanEditGrantedMatterTaskButCannotVerifyDeadline() throws Exception {
        long admin = userId(ADMIN_EMAIL), matterId = matter("counsel-task", admin);
        long counsel = user("task-counsel", "COUNSEL", null, matterId);
        MockHttpSession session = login(email(counsel));
        long taskId = createTask(session, matterId);
        mvc.perform(put("/api/tasks/{id}", taskId).session(session).with(csrf()).contentType("application/json")
                        .content("{\"title\":\"Edited\",\"description\":\"updated\",\"priority\":\"HIGH\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.title").value("Edited"));
        long deadlineId = createDeadline(session, taskId, matterId, "INTERNAL");
        mvc.perform(post("/api/deadlines/{id}/verification", deadlineId).session(session).with(csrf())
                        .contentType("application/json").content("{\"verificationState\":\"VERIFIED\"}"))
                .andExpect(status().isForbidden());
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM audit_event WHERE action='ACCESS_DENIED' " +
                "AND entity_type='DEADLINE' AND entity_id=?", Integer.class, deadlineId)).isEqualTo(1);
    }

    @Test
    void taskAndDeadlineWithSeveralContextsRequireEveryGrant() throws Exception {
        long admin = userId(ADMIN_EMAIL), matterId = matter("multi-context", admin), patentId = patent(admin);
        long counsel = user("multi-context-counsel", "COUNSEL", null, matterId);
        String taskBody = "{\"matterId\":" + matterId + ",\"patentId\":" + patentId +
                ",\"title\":\"Cross context\",\"priority\":\"MEDIUM\"}";
        MvcResult taskResult = mvc.perform(post("/api/tasks").session(adminSession()).with(csrf()).contentType("application/json").content(taskBody))
                .andExpect(status().isCreated()).andReturn();
        long taskId = readLong(taskResult, "$.id");
        MockHttpSession matterOnly = login(email(counsel));
        mvc.perform(get("/api/tasks/{id}", taskId).session(matterOnly)).andExpect(status().isForbidden());
        MvcResult deadlineResult = mvc.perform(post("/api/deadlines").session(adminSession()).with(csrf()).contentType("application/json")
                        .content("{\"taskId\":" + taskId + ",\"deadlineKind\":\"FILING\",\"origin\":\"EXTERNAL\",\"dueDate\":\"2030-01-01\"}"))
                .andExpect(status().isCreated()).andReturn();
        long deadlineId = readLong(deadlineResult, "$.id");
        mvc.perform(get("/api/deadlines/{id}", deadlineId).session(matterOnly)).andExpect(status().isForbidden());
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM audit_event WHERE action='ACCESS_DENIED' " +
                "AND entity_type='TASK' AND entity_id=?", Integer.class, taskId)).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM audit_event WHERE action='ACCESS_DENIED' " +
                "AND entity_type='DEADLINE' AND entity_id=?", Integer.class, deadlineId)).isEqualTo(1);
    }

    @Test
    void taskTransitionsAndAssigneeReactivationAreAuditedWithoutDuplicateRows() throws Exception {
        long admin = userId(ADMIN_EMAIL), matterId = matter("task-state", admin),
                counsel = user("task-owner", "COUNSEL", null, matterId), assignee = user("task-assignee", null, null, null);
        MockHttpSession session = login(email(counsel));
        long task = createTask(session, matterId);
        taskTransition(task, session, "IN_PROGRESS").andExpect(status().isOk());
        taskTransition(task, session, "BLOCKED").andExpect(status().isOk());
        taskTransition(task, session, "IN_PROGRESS").andExpect(status().isOk());
        taskTransition(task, session, "COMPLETED").andExpect(status().isOk()).andExpect(jsonPath("$.completedAt").isNotEmpty());
        taskTransition(task, session, "CANCELLED").andExpect(status().isConflict());
        mvc.perform(post("/api/tasks/{id}/assignees/{userId}", task, assignee).session(session).with(csrf()))
                .andExpect(status().isOk());
        mvc.perform(delete("/api/tasks/{id}/assignees/{userId}", task, assignee).session(session).with(csrf()))
                .andExpect(status().isNoContent());
        mvc.perform(post("/api/tasks/{id}/assignees/{userId}", task, assignee).session(session).with(csrf()))
                .andExpect(status().isOk());
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM task_assignee WHERE task_id=? AND user_id=?", Integer.class, task, assignee)).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT assignment_status FROM task_assignee WHERE task_id=? AND user_id=?", String.class, task, assignee)).isEqualTo("ACTIVE");
        long inactive = disabledUser();
        mvc.perform(post("/api/tasks/{id}/assignees/{userId}", task, inactive).session(session).with(csrf()))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("INACTIVE_TASK_ASSIGNEE"));
        long cancelledTask = createTask(session, matterId);
        taskTransition(cancelledTask, session, "CANCELLED").andExpect(status().isOk());
        taskTransition(cancelledTask, session, "IN_PROGRESS").andExpect(status().isConflict());
        long blockedCancel = createTask(session, matterId);
        taskTransition(blockedCancel, session, "IN_PROGRESS").andExpect(status().isOk());
        taskTransition(blockedCancel, session, "BLOCKED").andExpect(status().isOk());
        taskTransition(blockedCancel, session, "CANCELLED").andExpect(status().isOk());
        long inProgressCancel = createTask(session, matterId);
        taskTransition(inProgressCancel, session, "IN_PROGRESS").andExpect(status().isOk());
        taskTransition(inProgressCancel, session, "CANCELLED").andExpect(status().isOk());
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM audit_event WHERE entity_type='TASK' AND entity_id=? " +
                "AND action='TASK_STATUS_CHANGED'", Integer.class, task)).isEqualTo(4);
    }

    @Test
    void analystDeadlineSubmissionIsPendingAndDeadlineTransitionsAndSupersedeAreAtomic() throws Exception {
        long admin = userId(ADMIN_EMAIL), matterId = matter("deadline-state", admin);
        long analyst = user("deadline-analyst", "IP_ANALYST", null, matterId);
        MockHttpSession session = login(email(analyst));
        long oldId = createDeadline(session, null, matterId, "EXTERNAL");
        assertThat(jdbc.queryForObject("SELECT verification_state FROM deadline WHERE deadline_id=?", String.class, oldId)).isEqualTo("PENDING_REVIEW");
        mvc.perform(post("/api/deadlines").session(session).with(csrf()).contentType("application/json")
                        .content("{\"matterId\":" + matterId + ",\"deadlineKind\":\"FILING\",\"origin\":\"INTERNAL\"," +
                                "\"dueDate\":\"2030-01-01\",\"verificationState\":\"VERIFIED\"}"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("ANALYST_PENDING_REVIEW_REQUIRED"));
        MvcResult result = mvc.perform(post("/api/deadlines/{id}/supersede", oldId).session(session).with(csrf())
                        .contentType("application/json").content("{\"dueDate\":\"2030-01-02\",\"reason\":\"Corrected source date\"}"))
                .andExpect(status().isCreated()).andReturn();
        long replacementId = readLong(result, "$.id");
        assertThat(jdbc.queryForObject("SELECT status FROM deadline WHERE deadline_id=?", String.class, oldId)).isEqualTo("SUPERSEDED");
        assertThat(jdbc.queryForObject("SELECT superseded_deadline_id FROM deadline WHERE deadline_id=?", Long.class, replacementId)).isEqualTo(oldId);
        mvc.perform(post("/api/deadlines/{id}/supersede", oldId).session(session).with(csrf())
                        .contentType("application/json").content("{\"dueDate\":\"2031-01-02\",\"reason\":\"Second correction\"}"))
                .andExpect(status().isConflict());
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM audit_event WHERE entity_type='DEADLINE' AND entity_id=? " +
                "AND action IN ('DEADLINE_SUPERSEDED','DEADLINE_REPLACEMENT_CREATED')", Integer.class, oldId) +
                jdbc.queryForObject("SELECT COUNT(*) FROM audit_event WHERE entity_type='DEADLINE' AND entity_id=? " +
                        "AND action='DEADLINE_REPLACEMENT_CREATED'", Integer.class, replacementId)).isEqualTo(2);

        long open = createDeadline(session, null, matterId, "INTERNAL");
        deadlineTransition(open, session, "COMPLETED").andExpect(status().isOk());
        long another = createDeadline(session, null, matterId, "INTERNAL");
        deadlineTransition(another, session, "CANCELLED").andExpect(status().isOk());
        deadlineTransition(another, session, "COMPLETED").andExpect(status().isConflict());
        long reviewer = user("deadline-reviewer", "IP_MANAGER", null, matterId);
        mvc.perform(post("/api/deadlines/{id}/verification", another).session(login(email(reviewer))).with(csrf())
                        .contentType("application/json").content("{\"verificationState\":\"REJECTED\",\"reason\":\"Source mismatch\"}"))
                .andExpect(status().isConflict());
        long reviewable = createDeadline(session, null, matterId, "INTERNAL");
        mvc.perform(post("/api/deadlines/{id}/verification", reviewable).session(login(email(reviewer))).with(csrf())
                        .contentType("application/json").content("{\"verificationState\":\"VERIFIED\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.verifiedByUserId").value(reviewer));
    }

    @Test
    void failedSupersedeAuditRollsBackReplacementAndOldStatus() throws Exception {
        long admin = userId(ADMIN_EMAIL), matterId = matter("deadline-rollback", admin);
        MockHttpSession session = adminSession();
        long oldId = createDeadline(session, null, matterId, "EXTERNAL");
        doAnswer(invocation -> {
            if ("DEADLINE_SUPERSEDED".equals(invocation.getArgument(3)))
                throw new DataAccessResourceFailureException("forced audit failure");
            return invocation.callRealMethod();
        }).when(auditWriter).write(anyLong(), anyString(), anyLong(), anyString(), nullable(Object.class), nullable(Object.class));
        mvc.perform(post("/api/deadlines/{id}/supersede", oldId).session(session).with(csrf()).contentType("application/json")
                        .content("{\"dueDate\":\"2032-02-02\",\"reason\":\"audit rollback\"}"))
                .andExpect(status().is5xxServerError());
        assertThat(jdbc.queryForObject("SELECT status FROM deadline WHERE deadline_id=?", String.class, oldId)).isEqualTo("OPEN");
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM deadline WHERE superseded_deadline_id=?", Integer.class, oldId)).isZero();
    }

    @Test
    void taskAndDeadlineListsApplyScopeBeforePagination() throws Exception {
        long admin = userId(ADMIN_EMAIL), matterA = matter("paging-a", admin), matterB = matter("paging-b", admin);
        long user = user("paging-counsel", "COUNSEL", null, matterA);
        MockHttpSession session = login(email(user));
        long visibleTask = createTask(session, matterA);
        long hiddenTask = createTask(adminSession(), matterB);
        createDeadline(session, visibleTask, matterA, "INTERNAL");
        createDeadline(adminSession(), hiddenTask, matterB, "INTERNAL");
        mvc.perform(get("/api/tasks?page=0&size=1").session(session)).andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1)).andExpect(jsonPath("$.content[0].id").value(visibleTask));
        mvc.perform(get("/api/deadlines?page=0&size=1").session(session)).andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1)).andExpect(jsonPath("$.content.length()").value(1));
        mvc.perform(get("/api/deadlines?matter={matter}&status=OPEN&origin=INTERNAL&dueFrom=2029-01-01&dueTo=2031-01-01", matterA)
                        .session(session)).andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(1));
        mvc.perform(get("/api/tasks?matter={matter}&status=OPEN&assignee={user}", matterA, user).session(session))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(0));
        mvc.perform(post("/api/tasks/{id}/assignees/{userId}", visibleTask, user).session(session).with(csrf()))
                .andExpect(status().isOk());
        mvc.perform(get("/api/tasks?matter={matter}&status=OPEN&assignee={user}", matterA, user).session(session))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(1));
        mvc.perform(get("/api/matters?status=OPEN&type=OTHER&owner={owner}", userId(ADMIN_EMAIL)).session(session))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(1));
    }

    @Test
    void taskAssigneeOptionsRequireTaskEditAccessAndExcludeInactiveUsers() throws Exception {
        long admin = userId(ADMIN_EMAIL);
        long matterId = matter("assignee-options", admin);
        long taskId = createTask(adminSession(), matterId);
        long inactiveUser = disabledUser();

        mvc.perform(get("/api/tasks/{id}/assignee-options", taskId).param("page", "0").param("size", "100")
                        .session(adminSession()))
                .andExpect(status().isOk())
                .andExpect(jsonPath(("$.content[?(@.userId == " + inactiveUser + ")]")).isEmpty());

        long unauthorized = user("assignee-options-no-grant", null, null, null);
        mvc.perform(get("/api/tasks/{id}/assignee-options", taskId)
                        .session(login(email(unauthorized))))
                .andExpect(status().isForbidden());
    }

    private org.springframework.test.web.servlet.ResultActions transition(String path, MockHttpSession session, String status) throws Exception {
        return mvc.perform(post(path).session(session).with(csrf()).contentType("application/json").content("{\"status\":\"" + status + "\"}"));
    }
    private org.springframework.test.web.servlet.ResultActions taskTransition(long id, MockHttpSession session, String status) throws Exception {
        return transition("/api/tasks/" + id + "/transition", session, status);
    }
    private org.springframework.test.web.servlet.ResultActions deadlineTransition(long id, MockHttpSession session, String status) throws Exception {
        return transition("/api/deadlines/" + id + "/transition", session, status);
    }
    private long createTask(MockHttpSession session, long matterId) throws Exception {
        String body = "{\"matterId\":" + matterId + ",\"title\":\"Task " + UUID.randomUUID() + "\",\"priority\":\"MEDIUM\"}";
        MvcResult result = mvc.perform(post("/api/tasks").session(session).with(csrf()).contentType("application/json").content(body))
                .andExpect(status().isCreated()).andReturn();
        return readLong(result, "$.id");
    }
    private long createDeadline(MockHttpSession session, Long taskId, long matterId, String origin) throws Exception {
        String task = taskId == null ? "" : "\"taskId\":" + taskId + ",";
        String body = "{" + task + "\"matterId\":" + matterId + ",\"deadlineKind\":\"FILING\",\"origin\":\"" + origin +
                "\",\"dueDate\":\"2030-01-01\"}";
        MvcResult result = mvc.perform(post("/api/deadlines").session(session).with(csrf()).contentType("application/json").content(body))
                .andExpect(status().isCreated()).andReturn();
        return readLong(result, "$.id");
    }
    private long matter(String suffix, long owner) {
        String number = "M-" + suffix + "-" + UUID.randomUUID();
        jdbc.update("INSERT INTO legal_matter(matter_number,title,matter_type,status,owner_user_id,confidentiality_classification,opened_on) " +
                "VALUES (?,?,'OTHER','OPEN',?,'CONFIDENTIAL',UTC_DATE())", number, "Matter " + suffix, owner);
        return jdbc.queryForObject("SELECT matter_id FROM legal_matter WHERE matter_number=?", Long.class, number);
    }
    private long product(long owner) {
        String code = "MATTER-P-" + UUID.randomUUID();
        jdbc.update("INSERT INTO product(product_code,name,status,created_by_user_id) VALUES (?,?,'ACTIVE',?)", code, "Matter product", owner);
        return jdbc.queryForObject("SELECT product_id FROM product WHERE product_code=?", Long.class, code);
    }
    private long patent(long owner) {
        long jurisdiction = jdbc.queryForObject("SELECT jurisdiction_id FROM jurisdiction WHERE code='US'", Long.class);
        String identifier = "MATTER-" + UUID.randomUUID();
        jdbc.update("INSERT INTO patent_record(jurisdiction_id,record_kind,normalized_identifier,identifier_display,title,created_by_user_id) " +
                "VALUES (?,'GRANT',?,?,?,?)", jurisdiction, identifier, identifier, "Matter patent", owner);
        return jdbc.queryForObject("SELECT patent_id FROM patent_record WHERE jurisdiction_id=? AND normalized_identifier=? AND record_kind='GRANT'",
                Long.class, jurisdiction, identifier);
    }
    private long protection() {
        long jurisdiction = jdbc.queryForObject("SELECT jurisdiction_id FROM jurisdiction WHERE code='US'", Long.class);
        long type = jdbc.queryForObject("SELECT protection_type_id FROM protection_type WHERE code='US_REGULATORY_EXCLUSIVITY'", Long.class);
        jdbc.update("INSERT INTO protection_record(jurisdiction_id,protection_type_id,external_identifier,title,authority) " +
                "VALUES (?,?,?,?,'Test authority')", jurisdiction, type, "PR-" + UUID.randomUUID(), "Matter protection");
        return jdbc.queryForObject("SELECT protection_record_id FROM protection_record WHERE title='Matter protection' " +
                "ORDER BY protection_record_id DESC LIMIT 1", Long.class);
    }
    private long portfolio(long owner) {
        String name = "Matter portfolio " + UUID.randomUUID();
        jdbc.update("INSERT INTO portfolio(name,status,created_by_user_id) VALUES (?,'ACTIVE',?)", name, owner);
        return jdbc.queryForObject("SELECT portfolio_id FROM portfolio WHERE name=?", Long.class, name);
    }
    private long disabledUser() {
        String email = "disabled-" + UUID.randomUUID() + "@example.invalid";
        jdbc.update("INSERT INTO app_user(email,password_hash,display_name,account_status) VALUES (?,?,'Disabled','DISABLED')", email, encoder.encode("password"));
        return jdbc.queryForObject("SELECT user_id FROM app_user WHERE email=?", Long.class, email);
    }
    private long user(String suffix, String role, Long portfolioId, Long matterId) {
        String email = suffix + "-" + UUID.randomUUID() + "@example.invalid";
        jdbc.update("INSERT INTO app_user(email,password_hash,display_name,account_status) VALUES (?,?,?,'ACTIVE')",
                email, encoder.encode("password"), suffix);
        long id = jdbc.queryForObject("SELECT user_id FROM app_user WHERE email=?", Long.class, email);
        if (role != null && (portfolioId != null || matterId != null))
            assignment(id, role, portfolioId == null ? "MATTER" : "PORTFOLIO", portfolioId, matterId, null);
        return id;
    }
    private long assignment(long userId, String role, String scope, Long portfolioId, Long matterId, Instant expiry) {
        long roleId = jdbc.queryForObject("SELECT role_id FROM role WHERE role_key=?", Long.class, role);
        jdbc.update("INSERT INTO user_role_assignment(user_id,role_id,portfolio_id,matter_id,scope_type,expires_at,granted_by_user_id) " +
                        "VALUES (?,?,?,?,?,?,?)", userId, roleId, portfolioId, matterId, scope,
                expiry == null ? null : Timestamp.from(expiry), userId);
        return jdbc.queryForObject("SELECT assignment_id FROM user_role_assignment WHERE user_id=? ORDER BY assignment_id DESC LIMIT 1", Long.class, userId);
    }
    private String matterJson(String suffix, long owner) {
        return "{\"matterNumber\":\"" + suffix + "-" + UUID.randomUUID() + "\",\"title\":\"Created\",\"matterType\":\"OTHER\"," +
                "\"ownerUserId\":" + owner + ",\"confidentialityClassification\":\"CONFIDENTIAL\",\"openedOn\":\"2026-01-01\"}";
    }
    private MockHttpSession adminSession() throws Exception { return login(ADMIN_EMAIL); }
    private MockHttpSession login(String email) throws Exception {
        MvcResult result = mvc.perform(post("/api/auth/login").with(csrf()).contentType("application/json")
                        .content("{\"email\":\"" + email + "\",\"password\":\"" + (email.equals(ADMIN_EMAIL) ? ADMIN_PASSWORD : "password") + "\"}"))
                .andExpect(status().isOk()).andReturn();
        return (MockHttpSession) result.getRequest().getSession(false);
    }
    private long userId(String email) { return jdbc.queryForObject("SELECT user_id FROM app_user WHERE email=?", Long.class, email); }
    private String email(long userId) { return jdbc.queryForObject("SELECT email FROM app_user WHERE user_id=?", String.class, userId); }
    private long readLong(MvcResult result, String path) throws Exception {
        return Long.parseLong(com.jayway.jsonpath.JsonPath.read(result.getResponse().getContentAsString(), path).toString());
    }
}
