package com.ipguard.patent;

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

import java.time.Instant;
import java.util.UUID;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@Testcontainers
@SpringBootTest
@AutoConfigureMockMvc
class PatentApiIntegrationTest {
    private static final String BOOTSTRAP_EMAIL = "patent-api-bootstrap@example.invalid";
    private static final String BOOTSTRAP_PASSWORD = "patent-api-bootstrap-password";

    @Container
    static final MySQLContainer<?> MYSQL = new MySQLContainer<>("mysql:8.4")
            .withDatabaseName("ipguard_patent_api_test").withUsername("patent_api_test").withPassword("patent_api_test")
            .withCommand("--log-bin-trust-function-creators=1");

    @DynamicPropertySource
    static void database(DynamicPropertyRegistry properties) {
        properties.add("spring.datasource.url", MYSQL::getJdbcUrl);
        properties.add("spring.datasource.username", MYSQL::getUsername);
        properties.add("spring.datasource.password", MYSQL::getPassword);
        properties.add("BOOTSTRAP_ADMIN_EMAIL", () -> BOOTSTRAP_EMAIL);
        properties.add("BOOTSTRAP_ADMIN_DISPLAY_NAME", () -> "Patent API Bootstrap");
        properties.add("BOOTSTRAP_ADMIN_PASSWORD", () -> BOOTSTRAP_PASSWORD);
    }

    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;
    @Autowired PasswordEncoder passwordEncoder;

    @Test
    void authenticatedUserCanListActiveJurisdictionsInCodeOrder() throws Exception {
        MockHttpSession session = authenticatedUserWithoutRole();
        String suffix = UUID.randomUUID().toString().replace("-", "").substring(0, 8);
        String firstCode = "A-" + suffix;
        String inactiveCode = "M-" + suffix;
        String lastCode = "Z-" + suffix;
        jdbc.update("INSERT INTO jurisdiction(code,name,active) VALUES (?,?,TRUE)", firstCode, "First " + suffix);
        jdbc.update("INSERT INTO jurisdiction(code,name,active) VALUES (?,?,FALSE)", inactiveCode, "Inactive " + suffix);
        jdbc.update("INSERT INTO jurisdiction(code,name,active) VALUES (?,?,TRUE)", lastCode, "Last " + suffix);

        mvc.perform(get("/api/jurisdictions").session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(3))
                .andExpect(jsonPath("$[0].id").isNumber())
                .andExpect(jsonPath("$[0].code").value(firstCode))
                .andExpect(jsonPath("$[0].name").value("First " + suffix))
                .andExpect(jsonPath("$[0].active").doesNotExist())
                .andExpect(jsonPath("$[1].code").value("US"))
                .andExpect(jsonPath("$[2].code").value(lastCode));
    }

    @Test
    void jurisdictionListRequiresAuthentication() throws Exception {
        mvc.perform(get("/api/jurisdictions")).andExpect(status().isUnauthorized());
    }

    @Test
    void sourceReferenceCanBeCreatedReadAndAudited() throws Exception {
        UserSession user = userWithRole("IP_MANAGER");
        String sourceName = "Source " + UUID.randomUUID();
        MvcResult result = mvc.perform(post("/api/source-references").session(user.session()).with(csrf())
                        .contentType("application/json")
                        .content("{\"sourceName\":\"" + sourceName + "\",\"sourceType\":\"PUBLICATION\",\"citation\":\"Example\"}"))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.sourceName").value(sourceName)).andReturn();
        long id = id(result);
        mvc.perform(get("/api/source-references/{id}", id).session(user.session()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.sourceType").value("PUBLICATION"));
        assertAudit("SOURCE_REFERENCE", id, "SOURCE_REFERENCE_CREATED", user.id(), false, true);
    }

    @Test
    void patentIdentitySearchUpdateArchiveAndNormalizedDuplicate() throws Exception {
        UserSession user = userWithRole("IP_MANAGER");
        String suffix = UUID.randomUUID().toString();
        String display = "US 12/345-" + suffix;
        long patentId = createPatent(user, display, "Title " + suffix);

        mvc.perform(get("/api/patents").session(user.session()).param("jurisdictionCode", "US")
                        .param("recordKind", "APPLICATION").param("search", suffix))
                .andExpect(status().isOk()).andExpect(jsonPath("$.content.length()").value(1))
                .andExpect(jsonPath("$.pageNumber").value(0)).andExpect(jsonPath("$.pageSize").value(20))
                .andExpect(jsonPath("$.totalElements").value(1)).andExpect(jsonPath("$.totalPages").value(1));
        mvc.perform(get("/api/patents/{id}", patentId).session(user.session()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.jurisdictionCode").value("US"));

        mvc.perform(post("/api/patents").session(user.session()).with(csrf()).contentType("application/json")
                        .content(patentJson("us-12/345," + suffix, "APPLICATION", "duplicate")))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("DUPLICATE_PATENT"));

        mvc.perform(put("/api/patents/{id}", patentId).session(user.session()).with(csrf()).contentType("application/json")
                        .content("{\"title\":\"Updated " + suffix + "\",\"applicant\":\"Applicant\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.title").value("Updated " + suffix));
        assertAudit("PATENT_RECORD", patentId, "PATENT_RECORD_CREATED", user.id(), false, true);
        assertAudit("PATENT_RECORD", patentId, "PATENT_RECORD_UPDATED", user.id(), true, true);

        mvc.perform(post("/api/patents/{id}/archive", patentId).session(user.session()).with(csrf()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.archived").value(true));
        assertAudit("PATENT_RECORD", patentId, "PATENT_RECORD_ARCHIVED", user.id(), true, true);
        mvc.perform(get("/api/patents").session(user.session()).param("search", suffix))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(0));
        mvc.perform(get("/api/patents").session(user.session()).param("search", suffix).param("includeArchived", "true"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.content[0].archived").value(true));
    }

    @Test
    void observationsAreUnverifiedAppendOnlyAndVerificationIsAudited() throws Exception {
        UserSession user = userWithRole("IP_MANAGER");
        long patentId = createPatent(user, "OBS-" + UUID.randomUUID(), "Observation case");
        long sourceId = createSource(user);
        long grantedCode = jdbc.queryForObject("SELECT standard_status_code_id FROM standard_status_code WHERE code='GRANTED'", Long.class);
        String rawStatus = "Grant status " + UUID.randomUUID();
        long observationId = createObservation(user, patentId, rawStatus, grantedCode, sourceId, null, null);
        assertAudit("PATENT_STATUS_OBSERVATION", observationId,
                "PATENT_STATUS_OBSERVATION_CREATED", user.id(), false, true);

        mvc.perform(get("/api/patents/{id}/current-status", patentId).session(user.session()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.selected.verificationState").value("UNVERIFIED"))
                .andExpect(jsonPath("$.fallback").value(true));
        mvc.perform(post("/api/verify/status-observations/{id}/submit", observationId)
                        .session(user.session()).with(csrf()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.verificationState").value("PENDING_REVIEW"));
        assertAudit("PATENT_STATUS_OBSERVATION", observationId,
                "PATENT_STATUS_OBSERVATION_SUBMITTED", user.id(), true, true);
        mvc.perform(post("/api/verify/status-observations/{id}/decision", observationId)
                        .session(user.session()).with(csrf()).contentType("application/json")
                        .content("{\"decision\":\"VERIFIED\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.verificationState").value("VERIFIED"))
                .andExpect(jsonPath("$.verifiedBy").value(user.displayName()));
        assertAudit("PATENT_STATUS_OBSERVATION", observationId,
                "PATENT_STATUS_OBSERVATION_DECIDED", user.id(), true, true);
        mvc.perform(get("/api/patents/{id}/status-observations", patentId).session(user.session()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.content[0].id").value(observationId))
                .andExpect(jsonPath("$.content[0].recordedBy").value(user.displayName()))
                .andExpect(jsonPath("$.content[0].verifiedBy").value(user.displayName()))
                .andExpect(jsonPath("$.content[0].superseded").value(false));
        mvc.perform(get("/api/patents/{id}/current-status", patentId).session(user.session()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.selected.verificationState").value("VERIFIED"))
                .andExpect(jsonPath("$.fallback").value(false));
    }

    @Test
    void supersessionIsSingleUseAndMustStayWithinTheSamePatent() throws Exception {
        UserSession user = userWithRole("IP_MANAGER");
        long patentA = createPatent(user, "CORR-A-" + UUID.randomUUID(), "Correction A");
        long patentB = createPatent(user, "CORR-B-" + UUID.randomUUID(), "Correction B");
        long original = createObservation(user, patentA, "Old", null, null, null, null);
        createObservation(user, patentA, "Corrected", null, null, original, "Correction reason");

        mvc.perform(post("/api/patents/{id}/status-observations", patentA).session(user.session()).with(csrf())
                        .contentType("application/json").content(observationJson("Second correction", null, null, original, "Another reason")))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("OBSERVATION_ALREADY_SUPERSEDED"));
        long otherPatentObservation = createObservation(user, patentB, "Other patent status", null, null, null, null);
        mvc.perform(post("/api/patents/{id}/status-observations", patentA).session(user.session()).with(csrf())
                        .contentType("application/json").content(observationJson("Invalid correction", null, null,
                                otherPatentObservation, "Must not cross patent")))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("INVALID_CORRECTION"));
    }

    @Test
    void invalidTransitionsAndMinStateAreRejected() throws Exception {
        UserSession user = userWithRole("IP_MANAGER");
        long patentId = createPatent(user, "TRANS-" + UUID.randomUUID(), "Transitions");
        long observationId = createObservation(user, patentId, "Pending", null, null, null, null);
        mvc.perform(post("/api/verify/status-observations/{id}/decision", observationId)
                        .session(user.session()).with(csrf()).contentType("application/json")
                        .content("{\"decision\":\"VERIFIED\"}"))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("INVALID_VERIFICATION_TRANSITION"));
        mvc.perform(post("/api/verify/status-observations/{id}/submit", observationId)
                        .session(user.session()).with(csrf())).andExpect(status().isOk());
        mvc.perform(post("/api/verify/status-observations/{id}/submit", observationId)
                        .session(user.session()).with(csrf()))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("INVALID_VERIFICATION_TRANSITION"));
        mvc.perform(get("/api/patents/{id}/current-status", patentId).session(user.session()).param("minState", "verified"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("INVALID_MIN_STATE"));
        mvc.perform(get("/api/patents/{id}/current-status", patentId).session(user.session()).param("minState", "PENDING_REVIEW"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("INVALID_MIN_STATE"));
    }

    @Test
    void observedAtCannotBeInTheFuture() throws Exception {
        UserSession user = userWithRole("IP_MANAGER");
        long patentId = createPatent(user, "FUTURE-" + UUID.randomUUID(), "Future observation");
        mvc.perform(post("/api/patents/{id}/status-observations", patentId).session(user.session()).with(csrf())
                        .contentType("application/json").content("{\"rawStatus\":\"Future\",\"observedAt\":\"" +
                                Instant.now().plusSeconds(3600) + "\"}"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("INVALID_OBSERVED_AT"));
    }

    @Test
    void readOnlyCannotWriteAndAdminWithoutVerifyCannotDecide() throws Exception {
        UserSession readOnly = userWithRole("EXEC_VIEWER");
        mvc.perform(post("/api/patents").session(readOnly.session()).with(csrf()).contentType("application/json")
                        .content(patentJson("READONLY-" + UUID.randomUUID(), "APPLICATION", "No write")))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("FORBIDDEN"));
        UserSession manager = userWithRole("IP_MANAGER");
        long patentId = createPatent(manager, "READONLY-GET-" + UUID.randomUUID(), "Read allowed");
        mvc.perform(get("/api/patents/{id}", patentId).session(readOnly.session())).andExpect(status().isOk());

        UserSession admin = userWithRole("ADMIN");
        long adminPatent = createPatent(admin, "ADMIN-" + UUID.randomUUID(), "No verify");
        long observationId = createObservation(admin, adminPatent, "No verify", null, null, null, null);
        mvc.perform(post("/api/verify/status-observations/{id}/decision", observationId)
                        .session(admin.session()).with(csrf()).contentType("application/json")
                        .content("{\"decision\":\"REJECTED\"}"))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("FORBIDDEN"));
    }

    @Test
    void unauthenticatedAndMissingCsrfWritesAreRejected() throws Exception {
        mvc.perform(get("/api/patents")).andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
        UserSession user = userWithRole("IP_MANAGER");
        mvc.perform(post("/api/patents").session(user.session()).contentType("application/json")
                        .content(patentJson("CSRF-" + UUID.randomUUID(), "APPLICATION", "Missing token")))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("FORBIDDEN"));
    }

    @Test
    void auditInsertFailureRollsBackPatentCreation() throws Exception {
        UserSession user = userWithRole("IP_MANAGER");
        String display = "ROLLBACK-" + UUID.randomUUID();
        String normalized = display.replace("-", "");
        String trigger = "fail_patent_audit_" + UUID.randomUUID().toString().replace("-", "");
        jdbc.execute("CREATE TRIGGER " + trigger + " BEFORE INSERT ON audit_event FOR EACH ROW " +
                "SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='forced audit failure'");
        try {
            mvc.perform(post("/api/patents").session(user.session()).with(csrf()).contentType("application/json")
                            .content(patentJson(display, "APPLICATION", "Rollback")))
                    .andExpect(status().is5xxServerError());
            Integer count = jdbc.queryForObject("SELECT COUNT(*) FROM patent_record WHERE normalized_identifier=?", Integer.class, normalized);
            assertThat(count).isZero();
        } finally {
            jdbc.execute("DROP TRIGGER " + trigger);
        }
    }

    @Test
    void termObservationsAppendHistoryAndRejectInvalidCorrections() throws Exception {
        UserSession user=userWithRole("IP_MANAGER"); long patent=createPatent(user,"TERM-"+UUID.randomUUID(),"Term");
        long other=createPatent(user,"TERM-OTHER-"+UUID.randomUUID(),"Other");
        long first=id(mvc.perform(post("/api/patents/{id}/term-observations",patent).session(user.session()).with(csrf())
                .contentType("application/json").content(termJson("EXPIRY","REPORTED","2040-01-01",null,null)))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.recordedByUserId").value(user.id())).andReturn());
        long correction=id(mvc.perform(post("/api/patents/{id}/term-observations",patent).session(user.session()).with(csrf())
                .contentType("application/json").content(termJson("EXPIRY","ENTERED","2041-01-01",first,"Corrected")))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.supersedesObservationId").value(first)).andReturn());
        mvc.perform(get("/api/patents/{id}/term-observations",patent).session(user.session()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(2));
        mvc.perform(post("/api/patents/{id}/term-observations",other).session(user.session()).with(csrf())
                .contentType("application/json").content(termJson("EXPIRY","REPORTED","2042-01-01",correction,"Cross patent")))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("CROSS_PATENT_CORRECTION"));
        mvc.perform(post("/api/patents/{id}/term-observations",patent).session(user.session()).with(csrf())
                .contentType("application/json").content(termJson("EXPIRY","REPORTED","2042-01-01",first,"Second correction")))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("TERM_OBSERVATION_ALREADY_SUPERSEDED"));
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM audit_event WHERE entity_type='PATENT_TERM_OBSERVATION' AND action='PATENT_TERM_OBSERVATION_CREATED'",Integer.class)).isGreaterThanOrEqualTo(2);
        String auditAfter=jdbc.queryForObject("SELECT after_json FROM audit_event WHERE entity_type='PATENT_TERM_OBSERVATION' AND entity_id=? AND action='PATENT_TERM_OBSERVATION_CREATED'",String.class,first);
        assertThat(auditAfter.replaceAll("\\s+","")).contains("\"patentId\":"+patent,"\"dateKind\":\"EXPIRY\"","\"calculationKind\":\"REPORTED\"","\"actorUserId\":"+user.id());
        assertThat(jdbc.queryForObject("SELECT verification_state FROM patent_term_observation WHERE patent_term_observation_id=?",String.class,first)).isEqualTo("UNVERIFIED");
    }

    @Test
    void termKindsVerificationTransitionsAndCrossPortfolioScopeAreEnforced() throws Exception {
        UserSession user=userWithRole("IP_MANAGER"); long patent=createPatent(user,"TERM-V-"+UUID.randomUUID(),"Term verify");
        mvc.perform(post("/api/patents/{id}/term-observations",patent).session(user.session()).with(csrf()).contentType("application/json")
                .content(termJson("GRANT","REPORTED","2040-01-01",null,null))).andExpect(status().isBadRequest());
        mvc.perform(post("/api/patents/{id}/term-observations",patent).session(user.session()).with(csrf()).contentType("application/json")
                .content(termJson("EXPIRY","CALCULATED","2040-01-01",null,null))).andExpect(status().isBadRequest());
        long observation=id(mvc.perform(post("/api/patents/{id}/term-observations",patent).session(user.session()).with(csrf()).contentType("application/json")
                .content(termJson("EXPIRY","REPORTED","2040-01-01",null,null))).andExpect(status().isCreated()).andReturn());
        mvc.perform(post("/api/verify/patent-term-observations/{id}/decision",observation).session(user.session()).with(csrf()).contentType("application/json")
                .content("{\"decision\":\"VERIFIED\"}")).andExpect(status().isConflict());
        mvc.perform(post("/api/verify/patent-term-observations/{id}/submit",observation).session(user.session()).with(csrf()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.verificationState").value("PENDING_REVIEW"));
        mvc.perform(post("/api/verify/patent-term-observations/{id}/decision",observation).session(user.session()).with(csrf()).contentType("application/json")
                .content("{\"decision\":\"VERIFIED\"}")).andExpect(status().isOk());
        mvc.perform(post("/api/verify/patent-term-observations/{id}/decision",observation).session(user.session()).with(csrf()).contentType("application/json")
                .content("{\"decision\":\"REJECTED\"}")).andExpect(status().isConflict());
        mvc.perform(get("/api/patents/{id}/term-observations/current",patent).session(user.session()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.selected.id").value(observation));
        String portfolioName="Term Scope "+UUID.randomUUID();
        jdbc.update("INSERT INTO portfolio(name,status,created_by_user_id) VALUES (?,'ACTIVE',?)",portfolioName,user.id());
        long portfolio=jdbc.queryForObject("SELECT portfolio_id FROM portfolio WHERE name=?",Long.class,portfolioName);
        String email="term-scoped-"+UUID.randomUUID()+"@example.invalid", password="term-password";
        jdbc.update("INSERT INTO app_user(email,password_hash,display_name,account_status) VALUES (?,?,?,'ACTIVE')",email,passwordEncoder.encode(password),email);
        long scopedId=jdbc.queryForObject("SELECT user_id FROM app_user WHERE email=?",Long.class,email);
        long role=jdbc.queryForObject("SELECT role_id FROM role WHERE role_key='IP_ANALYST'",Long.class);
        jdbc.update("INSERT INTO user_role_assignment(user_id,role_id,portfolio_id,scope_type,granted_by_user_id) VALUES (?, ?, ?, 'PORTFOLIO', ?)",scopedId,role,portfolio,user.id());
        MvcResult login=mvc.perform(post("/api/auth/login").with(csrf()).contentType("application/json").content("{\"email\":\""+email+"\",\"password\":\""+password+"\"}")).andExpect(status().isOk()).andReturn();
        mvc.perform(get("/api/patents/{id}/term-observations",patent).session((MockHttpSession)login.getRequest().getSession(false)))
                .andExpect(status().isForbidden());
    }

    @Test
    void concurrentPatentTermDecisionsSerializeAndOnlyOneWins() throws Exception {
        UserSession submitter=userWithRole("IP_MANAGER"), reviewerA=userWithRole("IP_MANAGER"), reviewerB=userWithRole("IP_MANAGER");
        long patent=createPatent(submitter,"TERM-RACE-"+UUID.randomUUID(),"Term race");
        long observation=id(mvc.perform(post("/api/patents/{id}/term-observations",patent).session(submitter.session()).with(csrf())
                .contentType("application/json").content(termJson("EXPIRY","REPORTED","2040-01-01",null,null)))
                .andExpect(status().isCreated()).andReturn());
        mvc.perform(post("/api/verify/patent-term-observations/{id}/submit",observation).session(submitter.session()).with(csrf()))
                .andExpect(status().isOk());
        var executor=Executors.newFixedThreadPool(2);var ready=new CountDownLatch(2);var start=new CountDownLatch(1);
        try {
            Future<Integer> verified=executor.submit(()->termDecision(observation,"VERIFIED",reviewerA,ready,start));
            Future<Integer> rejected=executor.submit(()->termDecision(observation,"REJECTED",reviewerB,ready,start));
            assertThat(ready.await(10,TimeUnit.SECONDS)).isTrue();start.countDown();
            int one=verified.get(30,TimeUnit.SECONDS),two=rejected.get(30,TimeUnit.SECONDS);
            assertThat(List.of(one,two)).containsExactlyInAnyOrder(200,409);
            assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM audit_event WHERE entity_type='PATENT_TERM_OBSERVATION' AND entity_id=? AND action='PATENT_TERM_OBSERVATION_DECIDED'",Integer.class,observation)).isEqualTo(1);
        } finally {start.countDown();executor.shutdownNow();assertThat(executor.awaitTermination(10,TimeUnit.SECONDS)).isTrue();}
    }

    @Test
    void patentTermCreationRollsBackWhenAuditInsertFails() throws Exception {
        UserSession user=userWithRole("IP_MANAGER");long patent=createPatent(user,"TERM-ROLLBACK-"+UUID.randomUUID(),"Term rollback");
        String trigger="fail_term_audit_"+UUID.randomUUID().toString().replace("-","");
        jdbc.execute("CREATE TRIGGER "+trigger+" BEFORE INSERT ON audit_event FOR EACH ROW SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='forced audit failure'");
        try {
            mvc.perform(post("/api/patents/{id}/term-observations",patent).session(user.session()).with(csrf()).contentType("application/json")
                    .content(termJson("EXPIRY","REPORTED","2040-01-01",null,null))).andExpect(status().is5xxServerError());
            assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM patent_term_observation WHERE patent_id=?",Integer.class,patent)).isZero();
        } finally { jdbc.execute("DROP TRIGGER "+trigger); }
    }

    private int termDecision(long id,String decision,UserSession user,CountDownLatch ready,CountDownLatch start) throws Exception {
        ready.countDown();if(!start.await(10,TimeUnit.SECONDS))throw new IllegalStateException("decision barrier timed out");
        return mvc.perform(post("/api/verify/patent-term-observations/{id}/decision",id).session(user.session()).with(csrf())
                .contentType("application/json").content("{\"decision\":\""+decision+"\"}"))
                .andReturn().getResponse().getStatus();
    }

    private String termJson(String dateKind,String calculationKind,String date,Long supersedes,String reason){
        String json="{\"dateKind\":\""+dateKind+"\",\"dateValue\":\""+date+"\",\"calculationKind\":\""+calculationKind+"\"";
        if(supersedes!=null)json+=",\"supersedesObservationId\":"+supersedes;
        if(reason!=null)json+=",\"correctionReason\":\""+reason+"\"";
        return json+"}";
    }

    private UserSession userWithRole(String roleKey) throws Exception {
        String suffix = UUID.randomUUID().toString();
        String email = "patent-test-" + suffix + "@example.invalid";
        String password = "password-" + suffix;
        String displayName = "User " + suffix;
        jdbc.update("INSERT INTO app_user(email,password_hash,display_name,account_status) VALUES (?,?,?,'ACTIVE')",
                email, passwordEncoder.encode(password), displayName);
        long userId = jdbc.queryForObject("SELECT user_id FROM app_user WHERE email=?", Long.class, email);
        long roleId = jdbc.queryForObject("SELECT role_id FROM role WHERE role_key=?", Long.class, roleKey);
        jdbc.update("INSERT INTO user_role_assignment(user_id,role_id,scope_type,granted_by_user_id) VALUES (?,?,'GLOBAL',?)",
                userId, roleId, userId);
        MvcResult login = mvc.perform(post("/api/auth/login").with(csrf()).contentType("application/json")
                        .content("{\"email\":\"" + email + "\",\"password\":\"" + password + "\"}"))
                .andExpect(status().isOk()).andReturn();
        return new UserSession(userId, email, displayName,
                (MockHttpSession) login.getRequest().getSession(false));
    }

    private MockHttpSession authenticatedUserWithoutRole() throws Exception {
        String suffix = UUID.randomUUID().toString();
        String email = "jurisdiction-read-" + suffix + "@example.invalid";
        String password = "password-" + suffix;
        jdbc.update("INSERT INTO app_user(email,password_hash,display_name,account_status) VALUES (?,?,?,'ACTIVE')",
                email, passwordEncoder.encode(password), "Jurisdiction Reader " + suffix);
        MvcResult login = mvc.perform(post("/api/auth/login").with(csrf()).contentType("application/json")
                        .content("{\"email\":\"" + email + "\",\"password\":\"" + password + "\"}"))
                .andExpect(status().isOk()).andReturn();
        return (MockHttpSession) login.getRequest().getSession(false);
    }

    private long createPatent(UserSession user, String display, String title) throws Exception {
        MvcResult result = mvc.perform(post("/api/patents").session(user.session()).with(csrf()).contentType("application/json")
                        .content(patentJson(display, "APPLICATION", title)))
                .andExpect(status().isCreated()).andReturn();
        return id(result);
    }

    private long createSource(UserSession user) throws Exception {
        MvcResult result = mvc.perform(post("/api/source-references").session(user.session()).with(csrf())
                        .contentType("application/json")
                        .content("{\"sourceName\":\"Source " + UUID.randomUUID() + "\",\"sourceType\":\"PUBLICATION\"}"))
                .andExpect(status().isCreated()).andReturn();
        return id(result);
    }

    private long createObservation(UserSession user, long patentId, String raw, Long statusCodeId,
                                   Long sourceId, Long supersedesId, String reason) throws Exception {
        MvcResult result = mvc.perform(post("/api/patents/{id}/status-observations", patentId)
                        .session(user.session()).with(csrf()).contentType("application/json")
                        .content(observationJson(raw, statusCodeId, sourceId, supersedesId, reason)))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.verificationState").value("UNVERIFIED")).andReturn();
        return id(result);
    }

    private String observationJson(String raw, Long statusCodeId, Long sourceId, Long supersedesId, String reason) {
        StringBuilder json = new StringBuilder("{\"rawStatus\":\"").append(raw)
                .append("\",\"observedAt\":\"").append(Instant.now().minusSeconds(30)).append("\"");
        if (statusCodeId != null) json.append(",\"standardStatusCodeId\":").append(statusCodeId);
        if (sourceId != null) json.append(",\"sourceReferenceId\":").append(sourceId);
        if (supersedesId != null) json.append(",\"supersedesObservationId\":").append(supersedesId);
        if (reason != null) json.append(",\"correctionReason\":\"").append(reason).append("\"");
        return json.append('}').toString();
    }

    private String patentJson(String display, String kind, String title) {
        return "{\"jurisdictionCode\":\"US\",\"recordKind\":\"" + kind + "\",\"identifierDisplay\":\"" +
                display + "\",\"title\":\"" + title + "\"}";
    }

    private long id(MvcResult result) throws Exception {
        return Long.parseLong(com.jayway.jsonpath.JsonPath.read(result.getResponse().getContentAsString(), "$.id").toString());
    }

    private void assertAudit(String type, long id, String action, long actor, boolean before, boolean after) {
        var rows = jdbc.query("SELECT actor_user_id,before_json,after_json FROM audit_event " +
                        "WHERE entity_type=? AND entity_id=? AND action=? ORDER BY audit_event_id DESC LIMIT 1",
                (rs, row) -> new Object[]{rs.getLong(1), rs.getString(2), rs.getString(3)}, type, id, action);
        assertThat(rows).hasSize(1);
        assertThat(rows.getFirst()[0]).isEqualTo(actor);
        assertThat(rows.getFirst()[1] != null).isEqualTo(before);
        assertThat(rows.getFirst()[2] != null).isEqualTo(after);
    }

    private record UserSession(long id, String email, String displayName, MockHttpSession session) { }
}
