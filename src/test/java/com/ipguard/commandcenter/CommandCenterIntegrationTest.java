package com.ipguard.commandcenter;

import com.jayway.jsonpath.JsonPath;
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

import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Timestamp;
import java.sql.Types;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@Testcontainers
@SpringBootTest
@AutoConfigureMockMvc
class CommandCenterIntegrationTest {
    private static final String ADMIN_EMAIL = "command-center-admin@example.invalid";
    private static final String ADMIN_PASSWORD = "command-center-admin-password";
    private static final String USER_PASSWORD = "command-center-test-password";
    private static final String PROTECTION_DISCLAIMER = "Planning information only — not legal advice or launch clearance. " +
            "Patent expiry, regulatory exclusivity, and product associations do not establish a right to launch. " +
            "Obtain qualified legal review.";

    @Container
    static final MySQLContainer<?> MYSQL = new MySQLContainer<>("mysql:8.4")
            .withDatabaseName("ipguard_command_center_test")
            .withUsername("command_center_test")
            .withPassword("command_center_test");

    @DynamicPropertySource
    static void database(DynamicPropertyRegistry properties) {
        properties.add("spring.datasource.url", MYSQL::getJdbcUrl);
        properties.add("spring.datasource.username", MYSQL::getUsername);
        properties.add("spring.datasource.password", MYSQL::getPassword);
        properties.add("BOOTSTRAP_ADMIN_EMAIL", () -> ADMIN_EMAIL);
        properties.add("BOOTSTRAP_ADMIN_DISPLAY_NAME", () -> "Command Center Test Admin");
        properties.add("BOOTSTRAP_ADMIN_PASSWORD", () -> ADMIN_PASSWORD);
        properties.add("ipguard.command-center.verification-staleness-days", () -> "90");
        properties.add("ipguard.command-center.deadline-warning-days", () -> "14");
    }

    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;
    @Autowired PasswordEncoder passwordEncoder;

    @Test
    void verificationQueueClassifiesCurrentObservationsAndHonorsFilters() throws Exception {
        long admin = adminId();
        long matter = matter(admin);
        long patent = patent(admin);
        linkMatterPatent(matter, patent);
        LocalDate today = utcToday();

        long unverified = statusObservation(patent, admin, "UNVERIFIED", null, null);
        long pending = termObservation(patent, admin, "PENDING_REVIEW", null, null);
        statusObservation(patent, admin, "VERIFIED", today.minusDays(89), null);
        termObservation(patent, admin, "VERIFIED", today.minusDays(90), null);
        long stale = statusObservation(patent, admin, "VERIFIED", today.minusDays(91), null);
        long missingVerifiedAt = statusObservation(patent, admin, "VERIFIED", null, null);
        long rejected = statusObservation(patent, admin, "REJECTED", null, null);
        long superseded = statusObservation(patent, admin, "UNVERIFIED", null, null);
        long replacement = statusObservation(patent, admin, "UNVERIFIED", null, superseded);

        MvcResult result = mvc.perform(get("/api/command-center/verification-queue")
                        .param("matterId", Long.toString(matter)).session(adminSession()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(4))
                .andExpect(jsonPath("$.protectionDisclaimer").doesNotExist())
                .andReturn();
        List<Integer> staleAgeDays = JsonPath.read(result.getResponse().getContentAsString(),
                "$.content[?(@.reason == 'STALE_VERIFICATION')].ageDays");
        assertThat(staleAgeDays).containsExactly(91);
        assertThat(linkedRecordIds(result)).containsExactlyInAnyOrder(unverified, pending, stale, replacement)
                .doesNotContain(missingVerifiedAt, superseded, rejected);
        List<?> reasons = JsonPath.read(result.getResponse().getContentAsString(), "$.content[*].reason");
        assertThat(reasons.stream().map(Object::toString).toList())
                .contains("UNVERIFIED", "PENDING_REVIEW", "STALE_VERIFICATION");

        mvc.perform(get("/api/command-center/verification-queue")
                        .param("matterId", Long.toString(matter))
                        .param("recordType", "PATENT_TERM_OBSERVATION")
                        .session(adminSession()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].reason").value("PENDING_REVIEW"));

        mvc.perform(get("/api/command-center/verification-queue")
                        .param("matterId", Long.toString(matter)).param("reason", "STALE_VERIFICATION")
                        .param("recordType", "PATENT_STATUS_OBSERVATION").session(adminSession()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].linkedRecord.id").value(stale));
    }

    @Test
    void protectionDisclaimerAppearsOnlyWhenProtectionObservationsAreCountedOrReturned() throws Exception {
        long admin = adminId();
        long matter = matter(admin);
        long product = product(admin);
        long protection = protectionRecord(product);
        linkMatterProtection(matter, protection);
        long observation = protectionObservation(protection, admin, "UNVERIFIED", null, null);

        mvc.perform(get("/api/command-center/verification-queue")
                        .param("matterId", Long.toString(matter)).param("recordType", "PROTECTION_OBSERVATION")
                        .session(adminSession()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].linkedRecord.id").value(observation))
                .andExpect(jsonPath("$.content[0].sourcePath").value(
                        "/api/protection-records/" + protection + "/observations"))
                .andExpect(jsonPath("$.protectionDisclaimer").value(PROTECTION_DISCLAIMER));

        mvc.perform(get("/api/command-center/verification-queue")
                        .param("matterId", Long.toString(matter)).param("recordType", "PATENT_STATUS_OBSERVATION")
                        .session(adminSession()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(0))
                .andExpect(jsonPath("$.protectionDisclaimer").doesNotExist());

        mvc.perform(get("/api/command-center/summary").param("matterId", Long.toString(matter))
                        .session(adminSession()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.protectionDisclaimer").value(PROTECTION_DISCLAIMER));
    }

    @Test
    void deadlineQueueClassifiesUtcDateBoundariesAndAppliesFilters() throws Exception {
        long admin = adminId();
        long matter = matter(admin);
        LocalDate today = utcToday();
        long overdue = deadline(matter, null, today.minusDays(1), "OPEN", admin);
        long dueToday = deadline(matter, null, today, "OPEN", admin);
        long warningBoundary = deadline(matter, null, today.plusDays(14), "OPEN", admin);
        deadline(matter, null, today.plusDays(15), "OPEN", admin);
        deadline(matter, null, today.minusDays(3), "COMPLETED", admin);
        deadline(matter, null, today, "CANCELLED", admin);
        deadline(matter, null, today, "SUPERSEDED", admin);

        MvcResult result = mvc.perform(get("/api/command-center/deadline-queue")
                        .param("matterId", Long.toString(matter)).session(adminSession()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(3))
                .andExpect(jsonPath("$.utcDate").value(today.toString()))
                .andExpect(jsonPath("$.dateBasis").value("UTC_CALENDAR_DATE"))
                .andExpect(jsonPath("$.content[0].reason").value("OVERDUE"))
                .andExpect(jsonPath("$.content[0].severity").value("HIGH"))
                .andExpect(jsonPath("$.content[0].linkedRecord.id").value(overdue))
                .andReturn();
        assertThat(linkedRecordIds(result)).containsExactly(overdue, dueToday, warningBoundary);

        mvc.perform(get("/api/command-center/deadline-queue")
                        .param("matterId", Long.toString(matter)).param("reason", "APPROACHING")
                        .param("dueDateFrom", today.toString()).param("dueDateTo", today.plusDays(14).toString())
                        .session(adminSession()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(2))
                .andExpect(jsonPath("$.content[0].severity").value("MEDIUM"));
    }

    @Test
    void unassignedTaskQueueIncludesRemovedOnlyTasksAndExcludesActiveAssignments() throws Exception {
        long admin = adminId();
        long matter = matter(admin);
        long removedOnly = task(matter, "Removed-only task", "OPEN", "LOW", admin);
        long inProgress = task(matter, "In-progress task", "IN_PROGRESS", "HIGH", admin);
        long blocked = task(matter, "Blocked task", "BLOCKED", "MEDIUM", admin);
        long assigned = task(matter, "Assigned task", "OPEN", "HIGH", admin);
        task(matter, "Completed task", "COMPLETED", "HIGH", admin);
        task(matter, "Cancelled task", "CANCELLED", "HIGH", admin);
        long assignee = createUser(null, null, null, null, "Task Assignee").id();
        taskAssignee(removedOnly, assignee, "REMOVED");
        taskAssignee(assigned, assignee, "ACTIVE");

        MvcResult result = mvc.perform(get("/api/command-center/unassigned-tasks-queue")
                        .param("matterId", Long.toString(matter)).session(adminSession()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(3))
                .andExpect(jsonPath("$.content[0].severity").value("LOW"))
                .andExpect(jsonPath("$.content[0].linkedRecord.type").value("TASK"))
                .andExpect(jsonPath("$.content[0].sourcePath").value("/api/tasks/" + inProgress))
                .andExpect(jsonPath("$.content[0].owner.displayName").value("Command Center Test Admin"))
                .andReturn();
        assertThat(linkedRecordIds(result)).containsExactly(inProgress, blocked, removedOnly)
                .doesNotContain(assigned);

        mvc.perform(get("/api/command-center/unassigned-tasks-queue")
                        .param("matterId", Long.toString(matter)).param("reason", "UNASSIGNED")
                        .session(adminSession()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(3));
    }

    @Test
    void matterNumberFilterAppliesAcrossQueuesAndCombinesWithNumericMatterId() throws Exception {
        long admin = adminId();
        long targetMatter = matter(admin);
        long otherMatter = matter(admin);
        String matterNumber = jdbc.queryForObject("SELECT matter_number FROM legal_matter WHERE matter_id=?",
                String.class, targetMatter);
        long patent = patent(admin);
        linkMatterPatent(targetMatter, patent);
        statusObservation(patent, admin, "UNVERIFIED", null, null);
        deadline(targetMatter, null, utcToday(), "OPEN", admin);
        task(targetMatter, "Matter number filtered task", "OPEN", "MEDIUM", admin);
        task(otherMatter, "Other matter task", "OPEN", "MEDIUM", admin);

        mvc.perform(get("/api/command-center/verification-queue").param("matterNumber", matterNumber)
                        .session(adminSession()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(1));
        mvc.perform(get("/api/command-center/deadline-queue").param("matterNumber", matterNumber)
                        .session(adminSession()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(1));
        mvc.perform(get("/api/command-center/unassigned-tasks-queue").param("matterNumber", matterNumber)
                        .session(adminSession()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].linkedRecord.label").value("Matter number filtered task"));
        mvc.perform(get("/api/command-center/unassigned-tasks-queue")
                        .param("matterId", Long.toString(targetMatter)).param("matterNumber", matterNumber)
                        .session(adminSession()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(1));
        mvc.perform(get("/api/command-center/unassigned-tasks-queue")
                        .param("matterId", Long.toString(otherMatter)).param("matterNumber", matterNumber)
                        .session(adminSession()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(0));
        mvc.perform(get("/api/command-center/summary").param("matterNumber", matterNumber)
                        .session(adminSession()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.appliedFilters.matterNumber").value(matterNumber))
                .andExpect(jsonPath("$.verification.total").value(1))
                .andExpect(jsonPath("$.deadlines.total").value(1))
                .andExpect(jsonPath("$.unassignedTasks.total").value(1));
    }

    @Test
    void summaryCountsCompleteFilteredQueuesIndependentOfPagination() throws Exception {
        long admin = adminId();
        long matter = matter(admin);
        long patent = patent(admin);
        linkMatterPatent(matter, patent);
        statusObservation(patent, admin, "UNVERIFIED", null, null);
        termObservation(patent, admin, "PENDING_REVIEW", null, null);
        deadline(matter, null, utcToday().minusDays(1), "OPEN", admin);
        deadline(matter, null, utcToday(), "OPEN", admin);
        task(matter, "Summary task one", "OPEN", "LOW", admin);
        task(matter, "Summary task two", "BLOCKED", "HIGH", admin);

        MvcResult summary = mvc.perform(get("/api/command-center/summary")
                        .param("matterId", Long.toString(matter)).session(adminSession()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.thresholds.verificationStalenessDays").value(90))
                .andExpect(jsonPath("$.thresholds.deadlineWarningDays").value(14))
                .andExpect(jsonPath("$.appliedFilters.matterId").value(matter))
                .andExpect(jsonPath("$.appliedFilters.unassignedTaskReason").value("UNASSIGNED"))
                .andExpect(jsonPath("$.verification.total").value(2))
                .andExpect(jsonPath("$.verification.byReason.UNVERIFIED").value(1))
                .andExpect(jsonPath("$.verification.byReason.PENDING_REVIEW").value(1))
                .andExpect(jsonPath("$.deadlines.total").value(2))
                .andExpect(jsonPath("$.deadlines.byReason.OVERDUE").value(1))
                .andExpect(jsonPath("$.deadlines.byReason.APPROACHING").value(1))
                .andExpect(jsonPath("$.unassignedTasks.total").value(2))
                .andExpect(jsonPath("$.unassignedTasks.byReason.UNASSIGNED").value(2))
                .andExpect(jsonPath("$.dateBasis").value("UTC_CALENDAR_DATE"))
                .andReturn();
        assertThat(JsonPath.<String>read(summary.getResponse().getContentAsString(), "$.asOf")).endsWith("Z");
        assertThat(JsonPath.<String>read(summary.getResponse().getContentAsString(), "$.utcDate"))
                .isEqualTo(utcToday().toString());

        mvc.perform(get("/api/command-center/verification-queue").param("matterId", Long.toString(matter))
                        .param("page", "0").param("size", "1").session(adminSession()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(2))
                .andExpect(jsonPath("$.content.length()").value(1));
        mvc.perform(get("/api/command-center/verification-queue").param("matterId", Long.toString(matter))
                        .param("page", "1").param("size", "1").session(adminSession()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(2))
                .andExpect(jsonPath("$.content.length()").value(1));
        mvc.perform(get("/api/command-center/deadline-queue").param("matterId", Long.toString(matter))
                        .param("page", "0").param("size", "1").session(adminSession()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(2));
        mvc.perform(get("/api/command-center/unassigned-tasks-queue").param("matterId", Long.toString(matter))
                        .param("page", "0").param("size", "1").session(adminSession()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(2));

        mvc.perform(get("/api/command-center/summary").param("matterId", Long.toString(matter))
                        .param("verificationReason", "UNVERIFIED").param("deadlineReason", "OVERDUE")
                        .param("dueDateFrom", utcToday().minusDays(2).toString())
                        .param("dueDateTo", utcToday().toString()).session(adminSession()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.verification.total").value(1))
                .andExpect(jsonPath("$.deadlines.total").value(1))
                .andExpect(jsonPath("$.appliedFilters.verificationReason").value("UNVERIFIED"))
                .andExpect(jsonPath("$.appliedFilters.deadlineReason").value("OVERDUE"))
                .andExpect(jsonPath("$.appliedFilters.dueDateFrom").value(utcToday().minusDays(2).toString()));
    }

    @Test
    void portfolioScopeLimitsObservationsAndGlobalScopeCanReadThem() throws Exception {
        long admin = adminId();
        long portfolio = portfolio(admin);
        long product = product(admin);
        linkPortfolioProduct(portfolio, product, admin);
        long patent = patent(admin);
        linkPortfolioPatent(portfolio, patent, admin);
        long authorizedStatus = statusObservation(patent, admin, "UNVERIFIED", null, null);
        long protectedRecord = protectionRecord(product);
        long authorizedProtection = protectionObservation(protectedRecord, admin, "UNVERIFIED", null, null);

        long outsidePatent = patent(admin);
        long outsideStatus = statusObservation(outsidePatent, admin, "UNVERIFIED", null, null);
        long outsideProtection = protectionRecord(null);
        protectionObservation(outsideProtection, admin, "UNVERIFIED", null, null);

        User portfolioUser = createUser("IP_ANALYST", "PORTFOLIO", portfolio, null, "Portfolio Reader");
        mvc.perform(get("/api/command-center/verification-queue")
                        .param("recordType", "PATENT_STATUS_OBSERVATION")
                        .session(login(portfolioUser.email(), USER_PASSWORD)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].linkedRecord.id").value(authorizedStatus));
        mvc.perform(get("/api/command-center/verification-queue")
                        .param("recordType", "PROTECTION_OBSERVATION")
                        .session(login(portfolioUser.email(), USER_PASSWORD)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].linkedRecord.id").value(authorizedProtection))
                .andExpect(jsonPath("$.protectionDisclaimer").value(PROTECTION_DISCLAIMER));

        MvcResult global = mvc.perform(get("/api/command-center/verification-queue")
                        .param("reason", "UNVERIFIED").param("recordType", "PATENT_STATUS_OBSERVATION")
                        .param("size", "100")
                        .session(adminSession()))
                .andExpect(status().isOk()).andReturn();
        assertThat(linkedRecordIds(global)).contains(authorizedStatus);
        assertThat(linkedRecordIds(global)).contains(outsideStatus);
    }

    @Test
    void matterGrantScopesTasksAndDeadlinesWithoutGrantingObservationAccess() throws Exception {
        long admin = adminId();
        long allowedMatter = matter(admin);
        long hiddenMatter = matter(admin);
        long patent = patent(admin);
        long protection = protectionRecord(null);
        linkMatterPatent(allowedMatter, patent);
        linkMatterProtection(allowedMatter, protection);
        statusObservation(patent, admin, "UNVERIFIED", null, null);
        protectionObservation(protection, admin, "UNVERIFIED", null, null);

        long visibleTask = task(allowedMatter, "Matter-only task", "OPEN", "MEDIUM", admin);
        long hiddenTask = task(hiddenMatter, "Other matter task", "OPEN", "MEDIUM", admin);
        long linkedPatentTask = taskWithPatent(allowedMatter, patent, "Patent-context task", "OPEN", "HIGH", admin);
        long visibleDeadline = deadline(allowedMatter, null, utcToday(), "OPEN", admin);
        long hiddenDeadline = deadline(hiddenMatter, null, utcToday(), "OPEN", admin);
        long linkedPatentDeadline = deadlineWithPatent(allowedMatter, patent, utcToday(), "OPEN", admin);

        User counsel = createUser("COUNSEL", "MATTER", null, allowedMatter, "Matter Counsel");
        MockHttpSession session = login(counsel.email(), USER_PASSWORD);

        MvcResult taskRows = mvc.perform(get("/api/command-center/unassigned-tasks-queue").session(session))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(1)).andReturn();
        assertThat(linkedRecordIds(taskRows)).containsExactly(visibleTask)
                .doesNotContain(hiddenTask, linkedPatentTask);
        MvcResult deadlineRows = mvc.perform(get("/api/command-center/deadline-queue").session(session))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(1)).andReturn();
        assertThat(linkedRecordIds(deadlineRows)).containsExactly(visibleDeadline)
                .doesNotContain(hiddenDeadline, linkedPatentDeadline);

        mvc.perform(get("/api/command-center/verification-queue")
                        .param("matterId", Long.toString(allowedMatter))
                        .param("recordType", "PATENT_STATUS_OBSERVATION").session(session))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(0))
                .andExpect(jsonPath("$.protectionDisclaimer").doesNotExist());
        mvc.perform(get("/api/command-center/verification-queue")
                        .param("matterId", Long.toString(allowedMatter))
                        .param("recordType", "PROTECTION_OBSERVATION").session(session))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(0))
                .andExpect(jsonPath("$.protectionDisclaimer").doesNotExist());
    }

    @Test
    void userWithoutReadGrantsGetsEmptyQueuesAndZeroSummaryCounts() throws Exception {
        long admin = adminId();
        long matter = matter(admin);
        long patent = patent(admin);
        linkMatterPatent(matter, patent);
        statusObservation(patent, admin, "UNVERIFIED", null, null);
        deadline(matter, null, utcToday(), "OPEN", admin);
        task(matter, "Sensitive unassigned task", "OPEN", "HIGH", admin);
        User noGrant = createUser(null, null, null, null, "No Read Grant");
        MockHttpSession session = login(noGrant.email(), USER_PASSWORD);

        mvc.perform(get("/api/command-center/verification-queue").session(session))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(0))
                .andExpect(jsonPath("$.content.length()").value(0));
        mvc.perform(get("/api/command-center/deadline-queue").session(session))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(0));
        MvcResult tasks = mvc.perform(get("/api/command-center/unassigned-tasks-queue").session(session))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(0)).andReturn();
        assertThat(tasks.getResponse().getContentAsString()).doesNotContain("Sensitive unassigned task");
        mvc.perform(get("/api/command-center/summary").session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.verification.total").value(0))
                .andExpect(jsonPath("$.deadlines.total").value(0))
                .andExpect(jsonPath("$.unassignedTasks.total").value(0))
                .andExpect(jsonPath("$.verification.byReason.UNVERIFIED").value(0))
                .andExpect(jsonPath("$.deadlines.byReason.OVERDUE").value(0))
                .andExpect(jsonPath("$.unassignedTasks.byReason.UNASSIGNED").value(0));
    }

    private long statusObservation(long patentId, long recorderId, String state, LocalDate verifiedDate,
            Long supersededObservationId) {
        return insertId("INSERT INTO patent_status_observation " +
                "(patent_id,raw_status,observed_at,recorded_at,recorded_by_user_id,verification_state,verified_at,supersedes_observation_id) " +
                "VALUES (?,?,'2026-01-01 00:00:00','2026-01-01 00:00:00',?,?,?,?)", statement -> {
            statement.setLong(1, patentId);
            statement.setString(2, "Reported status");
            statement.setLong(3, recorderId);
            statement.setString(4, state);
            setVerifiedAt(statement, 5, verifiedDate);
            setNullableLong(statement, 6, supersededObservationId);
        });
    }

    private long termObservation(long patentId, long recorderId, String state, LocalDate verifiedDate,
            Long supersededObservationId) {
        return insertId("INSERT INTO patent_term_observation " +
                "(patent_id,date_kind,date_value,calculation_kind,recorded_by_user_id,recorded_at,verification_state," +
                "verified_at,supersedes_observation_id) VALUES (?,?,?,'REPORTED',?,'2026-01-01 00:00:00',?,?,?)",
                statement -> {
                    statement.setLong(1, patentId);
                    statement.setString(2, "TERM_REFERENCE");
                    statement.setObject(3, LocalDate.of(2030, 1, 1));
                    statement.setLong(4, recorderId);
                    statement.setString(5, state);
                    setVerifiedAt(statement, 6, verifiedDate);
                    setNullableLong(statement, 7, supersededObservationId);
                });
    }

    private long protectionObservation(long protectionId, long recorderId, String state, LocalDate verifiedDate,
            Long supersededObservationId) {
        return insertId("INSERT INTO protection_observation " +
                "(protection_record_id,reported_status,observed_at,recorded_at,recorded_by_user_id,verification_state," +
                "verified_at,supersedes_observation_id) VALUES (?,?,'2026-01-01 00:00:00','2026-01-01 00:00:00',?,?,?,?)",
                statement -> {
                    statement.setLong(1, protectionId);
                    statement.setString(2, "Reported protection status");
                    statement.setLong(3, recorderId);
                    statement.setString(4, state);
                    setVerifiedAt(statement, 5, verifiedDate);
                    setNullableLong(statement, 6, supersededObservationId);
                });
    }

    private long task(long matterId, String title, String state, String priority, long creatorId) {
        return insertId("INSERT INTO task(matter_id,title,status,priority,created_by_user_id) VALUES (?,?,?, ?,?)", statement -> {
            statement.setLong(1, matterId);
            statement.setString(2, title);
            statement.setString(3, state);
            statement.setString(4, priority);
            statement.setLong(5, creatorId);
        });
    }

    private long taskWithPatent(long matterId, long patentId, String title, String state, String priority, long creatorId) {
        return insertId("INSERT INTO task(matter_id,patent_id,title,status,priority,created_by_user_id) VALUES (?,?,?,?,?,?)", statement -> {
            statement.setLong(1, matterId);
            statement.setLong(2, patentId);
            statement.setString(3, title);
            statement.setString(4, state);
            statement.setString(5, priority);
            statement.setLong(6, creatorId);
        });
    }

    private long deadline(long matterId, Long taskId, LocalDate dueDate, String state, long recorderId) {
        return insertId("INSERT INTO deadline(task_id,matter_id,deadline_kind,origin,due_date,status,verification_state," +
                "recorded_by_user_id) VALUES (?,?, 'FILING','INTERNAL',?,?, 'UNVERIFIED',?)", statement -> {
            setNullableLong(statement, 1, taskId);
            statement.setLong(2, matterId);
            statement.setObject(3, dueDate);
            statement.setString(4, state);
            statement.setLong(5, recorderId);
        });
    }

    private long deadlineWithPatent(long matterId, long patentId, LocalDate dueDate, String state, long recorderId) {
        return insertId("INSERT INTO deadline(matter_id,patent_id,deadline_kind,origin,due_date,status,verification_state," +
                "recorded_by_user_id) VALUES (?,?, 'FILING','INTERNAL',?,?, 'UNVERIFIED',?)", statement -> {
            statement.setLong(1, matterId);
            statement.setLong(2, patentId);
            statement.setObject(3, dueDate);
            statement.setString(4, state);
            statement.setLong(5, recorderId);
        });
    }

    private void taskAssignee(long taskId, long userId, String state) {
        jdbc.update("INSERT INTO task_assignee(task_id,user_id,assignment_status) VALUES (?,?,?)", taskId, userId, state);
    }

    private long matter(long ownerId) {
        String suffix = UUID.randomUUID().toString();
        return insertId("INSERT INTO legal_matter(matter_number,title,matter_type,status,owner_user_id," +
                "confidentiality_classification,opened_on) VALUES (?,?,'OTHER','OPEN',?,'CONFIDENTIAL',?)", statement -> {
            statement.setString(1, "CC-" + suffix);
            statement.setString(2, "Command Center matter " + suffix);
            statement.setLong(3, ownerId);
            statement.setObject(4, utcToday());
        });
    }

    private long product(long ownerId) {
        String suffix = UUID.randomUUID().toString();
        return insertId("INSERT INTO product(product_code,name,status,created_by_user_id) VALUES (?,?,'ACTIVE',?)", statement -> {
            statement.setString(1, "CC-P-" + suffix);
            statement.setString(2, "Command Center product " + suffix);
            statement.setLong(3, ownerId);
        });
    }

    private long patent(long ownerId) {
        long jurisdiction = jdbc.queryForObject("SELECT jurisdiction_id FROM jurisdiction WHERE code='US'", Long.class);
        String suffix = UUID.randomUUID().toString();
        return insertId("INSERT INTO patent_record(jurisdiction_id,record_kind,normalized_identifier," +
                "identifier_display,title,created_by_user_id) VALUES (?,'GRANT',?,?,?,?)", statement -> {
            statement.setLong(1, jurisdiction);
            statement.setString(2, "CC-" + suffix);
            statement.setString(3, "CC-" + suffix);
            statement.setString(4, "Command Center patent " + suffix);
            statement.setLong(5, ownerId);
        });
    }

    private long protectionRecord(Long productId) {
        long jurisdiction = jdbc.queryForObject("SELECT jurisdiction_id FROM jurisdiction WHERE code='US'", Long.class);
        long type = jdbc.queryForObject("SELECT protection_type_id FROM protection_type " +
                "WHERE code='US_REGULATORY_EXCLUSIVITY'", Long.class);
        String suffix = UUID.randomUUID().toString();
        long protection = insertId("INSERT INTO protection_record(jurisdiction_id,protection_type_id," +
                "external_identifier,title,authority) VALUES (?,?,?,?,'Test authority')", statement -> {
            statement.setLong(1, jurisdiction);
            statement.setLong(2, type);
            statement.setString(3, "CC-PR-" + suffix);
            statement.setString(4, "Command Center protection " + suffix);
        });
        if (productId != null) {
            jdbc.update("INSERT INTO protection_product(protection_record_id,product_id,association_basis,review_state) " +
                    "VALUES (?,?, 'SAME_PRODUCT','CONFIRMED')", protection, productId);
        }
        return protection;
    }

    private long portfolio(long creatorId) {
        String suffix = UUID.randomUUID().toString();
        return insertId("INSERT INTO portfolio(name,status,created_by_user_id) VALUES (?,'ACTIVE',?)", statement -> {
            statement.setString(1, "Command Center portfolio " + suffix);
            statement.setLong(2, creatorId);
        });
    }

    private void linkPortfolioProduct(long portfolioId, long productId, long actorId) {
        jdbc.update("INSERT INTO portfolio_product(portfolio_id,product_id,added_by_user_id) VALUES (?,?,?)",
                portfolioId, productId, actorId);
    }

    private void linkPortfolioPatent(long portfolioId, long patentId, long actorId) {
        jdbc.update("INSERT INTO portfolio_patent(portfolio_id,patent_id,added_by_user_id) VALUES (?,?,?)",
                portfolioId, patentId, actorId);
    }

    private void linkMatterPatent(long matterId, long patentId) {
        jdbc.update("INSERT INTO matter_patent(matter_id,patent_id) VALUES (?,?)", matterId, patentId);
    }

    private void linkMatterProtection(long matterId, long protectionId) {
        jdbc.update("INSERT INTO matter_protection(matter_id,protection_record_id) VALUES (?,?)", matterId, protectionId);
    }

    private User createUser(String role, String scope, Long portfolioId, Long matterId, String displayName) {
        String email = "command-center-" + UUID.randomUUID() + "@example.invalid";
        jdbc.update("INSERT INTO app_user(email,password_hash,display_name,account_status) VALUES (?,?,?,'ACTIVE')",
                email, passwordEncoder.encode(USER_PASSWORD), displayName);
        long userId = jdbc.queryForObject("SELECT user_id FROM app_user WHERE email=?", Long.class, email);
        if (role != null) {
            long roleId = jdbc.queryForObject("SELECT role_id FROM role WHERE role_key=?", Long.class, role);
            jdbc.update("INSERT INTO user_role_assignment(user_id,role_id,portfolio_id,matter_id,scope_type,granted_by_user_id) " +
                            "VALUES (?,?,?,?,?,?)", userId, roleId, portfolioId, matterId, scope, adminId());
        }
        return new User(userId, email);
    }

    private long adminId() {
        return jdbc.queryForObject("SELECT user_id FROM app_user WHERE email=?", Long.class, ADMIN_EMAIL);
    }

    private MockHttpSession adminSession() throws Exception {
        return login(ADMIN_EMAIL, ADMIN_PASSWORD);
    }

    private MockHttpSession login(String email, String password) throws Exception {
        MvcResult result = mvc.perform(post("/api/auth/login").with(csrf()).contentType("application/json")
                        .content("{\"email\":\"" + email + "\",\"password\":\"" + password + "\"}"))
                .andExpect(status().isOk()).andReturn();
        return (MockHttpSession) result.getRequest().getSession(false);
    }

    private List<Long> linkedRecordIds(MvcResult result) throws Exception {
        List<?> values = JsonPath.read(result.getResponse().getContentAsString(), "$.content[*].linkedRecord.id");
        return values.stream().map(value -> ((Number) value).longValue()).toList();
    }

    private void setVerifiedAt(PreparedStatement statement, int parameter, LocalDate date) throws SQLException {
        if (date == null) statement.setNull(parameter, Types.TIMESTAMP);
        else statement.setTimestamp(parameter,
                Timestamp.from(date.atTime(12, 0).toInstant(ZoneOffset.UTC)));
    }

    private void setNullableLong(PreparedStatement statement, int parameter, Long value) throws SQLException {
        if (value == null) statement.setNull(parameter, Types.BIGINT);
        else statement.setLong(parameter, value);
    }

    private long insertId(String sql, StatementBinder binder) {
        org.springframework.jdbc.support.GeneratedKeyHolder key = new org.springframework.jdbc.support.GeneratedKeyHolder();
        jdbc.update(connection -> {
            PreparedStatement statement = connection.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS);
            binder.bind(statement);
            return statement;
        }, key);
        return key.getKey().longValue();
    }

    private LocalDate utcToday() {
        return LocalDate.now(ZoneOffset.UTC);
    }

    @FunctionalInterface
    private interface StatementBinder {
        void bind(PreparedStatement statement) throws SQLException;
    }

    private record User(long id, String email) { }
}
