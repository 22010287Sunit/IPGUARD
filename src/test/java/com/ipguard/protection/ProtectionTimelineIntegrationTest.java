package com.ipguard.protection;

import com.jayway.jsonpath.JsonPath;
import com.ipguard.domain.protection.ProtectionObservation;
import com.ipguard.protection.service.ProtectionObservationService;
import com.ipguard.product.service.ProductApiExceptions.Conflict;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.time.Instant;
import java.sql.Timestamp;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@Testcontainers
@SpringBootTest
@AutoConfigureMockMvc
class ProtectionTimelineIntegrationTest {
    private static final String BOOTSTRAP_EMAIL = "protection-test-bootstrap@example.invalid";
    private static final String BOOTSTRAP_PASSWORD = "protection-test-bootstrap-password";
    private static final String DISCLAIMER = "Planning information only — not legal advice or launch clearance. " +
            "Patent expiry, regulatory exclusivity, and product associations do not establish a right to launch. " +
            "Obtain qualified legal review.";

    @Container
    static final MySQLContainer<?> MYSQL = new MySQLContainer<>("mysql:8.4")
            .withDatabaseName("ipguard_protection_test")
            .withUsername("protection_test_app")
            .withPassword("protection_test_password")
            .withCommand("--log-bin-trust-function-creators=1");

    @DynamicPropertySource
    static void database(DynamicPropertyRegistry properties) {
        properties.add("spring.datasource.url", MYSQL::getJdbcUrl);
        properties.add("spring.datasource.username", MYSQL::getUsername);
        properties.add("spring.datasource.password", MYSQL::getPassword);
        properties.add("BOOTSTRAP_ADMIN_EMAIL", () -> BOOTSTRAP_EMAIL);
        properties.add("BOOTSTRAP_ADMIN_DISPLAY_NAME", () -> "Protection Timeline Bootstrap");
        properties.add("BOOTSTRAP_ADMIN_PASSWORD", () -> BOOTSTRAP_PASSWORD);
    }

    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;
    @Autowired PasswordEncoder passwordEncoder;
    @Autowired ProtectionObservationService observationService;

    @Test
    void migrationCreatesDocumentedTablesColumnsConstraintsAndSeedTypes() {
        assertThat(jdbc.queryForList("SELECT table_name FROM information_schema.tables " +
                "WHERE table_schema=DATABASE() AND table_name IN " +
                "('protection_type','protection_record','protection_product','protection_observation') " +
                "ORDER BY table_name", String.class)).containsExactly(
                "protection_observation", "protection_product", "protection_record", "protection_type");

        assertColumns("protection_type", "protection_type_id", "code", "label", "mechanism_class", "description", "active");
        assertColumns("protection_record", "protection_record_id", "jurisdiction_id", "protection_type_id",
                "external_identifier", "title", "authority", "archived", "created_at", "updated_at");
        assertColumns("protection_product", "protection_record_id", "product_id", "association_basis",
                "source_reference_id", "review_state", "created_at");
        assertColumns("protection_observation", "protection_observation_id", "protection_record_id",
                "reported_status", "start_date", "end_date", "date_semantics", "source_reference_id",
                "observed_at", "recorded_at", "recorded_by_user_id", "verification_state",
                "verified_by_user_id", "verified_at", "supersedes_observation_id", "correction_reason");

        assertThat(jdbc.queryForList("SELECT code FROM protection_type ORDER BY code", String.class))
                .containsExactly("PATENT_TERM_REFERENCE", "US_REGULATORY_EXCLUSIVITY");
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM flyway_schema_history " +
                "WHERE success=TRUE AND version='3' AND description='group c protection'", Integer.class)).isEqualTo(1);

        List<String> deleteRules = jdbc.queryForList("SELECT delete_rule FROM information_schema.referential_constraints " +
                "WHERE constraint_schema=DATABASE() AND table_name IN " +
                "('protection_record','protection_product','protection_observation')", String.class);
        assertThat(deleteRules).hasSize(10).containsOnly("RESTRICT");

        List<String> indexes = jdbc.queryForList("SELECT DISTINCT index_name FROM information_schema.statistics " +
                "WHERE table_schema=DATABASE() AND table_name IN " +
                "('protection_type','protection_record','protection_product','protection_observation')", String.class);
        assertThat(indexes).contains("uq_protection_type_code", "ix_protection_record_jurisdiction_type",
                "ix_protection_record_external_identifier", "ix_protection_product_product_id",
                "ix_protection_product_source_reference_id",
                "ix_protection_observation_record_verification_observed",
                "ix_protection_observation_source_reference", "uq_protection_observation_supersedes");

        assertThat(jdbc.queryForList("SELECT constraint_name FROM information_schema.table_constraints " +
                "WHERE constraint_schema=DATABASE() AND table_name='protection_observation' " +
                "AND constraint_type='CHECK'", String.class))
                .contains("chk_protection_observation_verification");
    }

    @Test
    void recordsSupportCrudFilteringPaginationAndArchive() throws Exception {
        UserSession user = userWithRole("IP_MANAGER");
        long productId = createProduct(user);
        long firstId = createProtectionRecord(user, "first-" + UUID.randomUUID(), "First title");
        long secondId = createProtectionRecord(user, "second-" + UUID.randomUUID(), "Second title");
        long pendingId = createProtectionRecord(user, "pending-" + UUID.randomUUID(), "Pending title");

        createAssociation(user, firstId, productId, null, "LABEL_REFERENCE", "PENDING_REVIEW");
        createAssociation(user, secondId, productId, null, "LABEL_REFERENCE", "PENDING_REVIEW");
        createAssociation(user, pendingId, productId, null, "LABEL_REFERENCE", "PENDING_REVIEW");
        createObservation(user, firstId, "ACTIVE", "2025-01-01", "2027-01-01", null, null, null);
        createObservation(user, secondId, "ACTIVE", "2026-01-01", "2026-12-31", null, null, null);
        createObservation(user, pendingId, "PENDING", "2026-01-01", "2026-12-31", null, null, null);

        mvc.perform(get("/api/protection-records").session(user.session())
                        .param("jurisdictionCode", "US")
                        .param("protectionTypeCode", "US_REGULATORY_EXCLUSIVITY")
                        .param("productId", Long.toString(productId)).param("status", "active")
                        .param("dateFrom", "2026-06-01").param("dateTo", "2026-12-31")
                        .param("page", "0").param("size", "1"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.content.length()").value(1))
                .andExpect(jsonPath("$.content[0].disclaimer").value(DISCLAIMER))
                .andExpect(jsonPath("$.pageNumber").value(0)).andExpect(jsonPath("$.pageSize").value(1))
                .andExpect(jsonPath("$.totalElements").value(2)).andExpect(jsonPath("$.totalPages").value(2));
        mvc.perform(get("/api/protection-records").session(user.session())
                        .param("jurisdictionCode", "US")
                        .param("protectionTypeCode", "US_REGULATORY_EXCLUSIVITY")
                        .param("productId", Long.toString(productId)).param("status", "ACTIVE")
                        .param("dateFrom", "2026-06-01").param("dateTo", "2026-12-31")
                        .param("page", "1").param("size", "1"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.content.length()").value(1))
                .andExpect(jsonPath("$.totalElements").value(2));
        mvc.perform(get("/api/protection-records").session(user.session())
                        .param("productId", Long.toString(productId)).param("status", "ACTIVE")
                        .param("dateFrom", "2028-01-01").param("dateTo", "2028-12-31"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(0));

        mvc.perform(put("/api/protection-records/{id}", firstId).session(user.session()).with(csrf())
                        .contentType("application/json").content(recordJson("first-updated", "Updated title", "FDA")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.title").value("Updated title"))
                .andExpect(jsonPath("$.disclaimer").value(DISCLAIMER));
        assertAudit("PROTECTION_RECORD", firstId, "PROTECTION_RECORD_UPDATED", user.id());

        mvc.perform(post("/api/protection-records/{id}/archive", secondId).session(user.session()).with(csrf()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.archived").value(true))
                .andExpect(jsonPath("$.disclaimer").value(DISCLAIMER));
        assertAudit("PROTECTION_RECORD", secondId, "PROTECTION_RECORD_ARCHIVED", user.id());
        mvc.perform(get("/api/protection-records/{id}", firstId).session(user.session()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.id").value(firstId));
        mvc.perform(get("/api/protection-records").session(user.session())
                        .param("productId", Long.toString(productId)).param("status", "ACTIVE")
                        .param("includeArchived", "true"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(2));
    }

    @Test
    void productAssociationsAreAuditedWhenCreatedUpdatedAndRemoved() throws Exception {
        UserSession user = userWithRole("IP_MANAGER");
        long productId = createProduct(user);
        long recordId = createProtectionRecord(user, "association-" + UUID.randomUUID(), "Association record");
        long sourceId = createSource(user);

        mvc.perform(post("/api/protection-records/{recordId}/products/{productId}", recordId, productId)
                        .session(user.session()).with(csrf()).contentType("application/json")
                        .content(associationJson("LABEL_REFERENCE", sourceId, "PENDING_REVIEW")))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.protectionRecordId").value(recordId))
                .andExpect(jsonPath("$.productId").value(productId))
                .andExpect(jsonPath("$.sourceReferenceId").value(sourceId))
                .andExpect(jsonPath("$.disclaimer").value(DISCLAIMER));
        assertAssociationAudit("PROTECTION_PRODUCT_ASSOCIATED", user.id(), recordId, productId,
                sourceId, null, null, "LABEL_REFERENCE", "PENDING_REVIEW");

        mvc.perform(get("/api/protection-records/{recordId}/products", recordId).session(user.session()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].disclaimer").value(DISCLAIMER));
        mvc.perform(get("/api/products/{productId}/protection-records", productId).session(user.session()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.content[0].protectionRecordId").value(recordId));

        mvc.perform(put("/api/protection-records/{recordId}/products/{productId}", recordId, productId)
                        .session(user.session()).with(csrf()).contentType("application/json")
                        .content(associationJson("REGULATORY_LISTING", sourceId, "VERIFIED")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.reviewState").value("VERIFIED"))
                .andExpect(jsonPath("$.sourceReferenceId").value(sourceId))
                .andExpect(jsonPath("$.disclaimer").value(DISCLAIMER));
        assertAssociationAudit("PROTECTION_PRODUCT_UPDATED", user.id(), recordId, productId,
                sourceId, "LABEL_REFERENCE", "PENDING_REVIEW", "REGULATORY_LISTING", "VERIFIED");

        mvc.perform(delete("/api/protection-records/{recordId}/products/{productId}", recordId, productId)
                        .session(user.session()).with(csrf()))
                .andExpect(status().isNoContent());
        mvc.perform(get("/api/protection-records/{recordId}/products/{productId}", recordId, productId)
                        .session(user.session()))
                .andExpect(status().isNotFound());
        assertAssociationAudit("PROTECTION_PRODUCT_REMOVED", user.id(), recordId, productId,
                sourceId, "REGULATORY_LISTING", "VERIFIED", null, null);
    }

    @Test
    void observationsRetainCorrectionHistoryAndRequireTheVerificationWorkflow() throws Exception {
        UserSession manager = userWithRole("IP_MANAGER");
        UserSession analyst = userWithRole("IP_ANALYST");
        long recordId = createProtectionRecord(manager, "observation-" + UUID.randomUUID(), "Observation record");
        long otherRecordId = createProtectionRecord(manager, "other-" + UUID.randomUUID(), "Other record");
        long sourceId = createSource(manager);
        long originalId = createObservation(manager, recordId, "ACTIVE", "2025-01-01", "2027-01-01",
                sourceId, null, null);

        mvc.perform(get("/api/verify/protection-observations/{id}", originalId).session(manager.session()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.recordedByUserId").value(manager.id()))
                .andExpect(jsonPath("$.recordedBy").value(manager.displayName()))
                .andExpect(jsonPath("$.sourceReferenceId").value(sourceId))
                .andExpect(jsonPath("$.verificationState").value("UNVERIFIED"))
                .andExpect(jsonPath("$.disclaimer").value(DISCLAIMER));
        assertAudit("PROTECTION_OBSERVATION", originalId, "PROTECTION_OBSERVATION_CREATED", manager.id());

        mvc.perform(post("/api/verify/protection-observations/{id}/decision", originalId)
                        .session(manager.session()).with(csrf()).contentType("application/json")
                        .content("{\"decision\":\"VERIFIED\"}"))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("INVALID_VERIFICATION_TRANSITION"));
        mvc.perform(post("/api/verify/protection-observations/{id}/submit", originalId)
                        .session(analyst.session()).with(csrf()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.verificationState").value("PENDING_REVIEW"));
        assertAudit("PROTECTION_OBSERVATION", originalId, "PROTECTION_OBSERVATION_SUBMITTED", analyst.id());
        mvc.perform(post("/api/verify/protection-observations/{id}/decision", originalId)
                        .session(analyst.session()).with(csrf()).contentType("application/json")
                        .content("{\"decision\":\"VERIFIED\"}"))
                .andExpect(status().isForbidden());
        mvc.perform(post("/api/verify/protection-observations/{id}/decision", originalId)
                        .session(manager.session()).with(csrf()).contentType("application/json")
                        .content("{\"decision\":\"VERIFIED\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.verificationState").value("VERIFIED"))
                .andExpect(jsonPath("$.verifiedByUserId").value(manager.id()))
                .andExpect(jsonPath("$.verifiedBy").value(manager.displayName()))
                .andExpect(jsonPath("$.disclaimer").value(DISCLAIMER));
        assertAudit("PROTECTION_OBSERVATION", originalId, "PROTECTION_OBSERVATION_DECIDED", manager.id());
        mvc.perform(post("/api/verify/protection-observations/{id}/decision", originalId)
                        .session(manager.session()).with(csrf()).contentType("application/json")
                        .content("{\"decision\":\"REJECTED\"}"))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("INVALID_VERIFICATION_TRANSITION"));

        long correctionId = createObservation(manager, recordId, "CORRECTED", "2025-01-01", "2027-01-01",
                sourceId, originalId, "Corrected source transcription");
        assertAudit("PROTECTION_OBSERVATION", correctionId, "PROTECTION_OBSERVATION_CREATED", manager.id());
        mvc.perform(get("/api/protection-records/{recordId}/observations", recordId)
                        .session(manager.session()).param("size", "10"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(2))
                .andExpect(jsonPath("$.content[0].id").value(correctionId))
                .andExpect(jsonPath("$.content[0].supersedesObservationId").value(originalId))
                .andExpect(jsonPath("$.content[0].correctionReason").value("Corrected source transcription"))
                .andExpect(jsonPath("$.content[0].disclaimer").value(DISCLAIMER))
                .andExpect(jsonPath("$.content[1].id").value(originalId))
                .andExpect(jsonPath("$.content[1].superseded").value(true))
                .andExpect(jsonPath("$.content[1].supersededBy").value(correctionId))
                .andExpect(jsonPath("$.content[1].verifiedByUserId").value(manager.id()));

        mvc.perform(post("/api/protection-records/{recordId}/observations", recordId)
                        .session(manager.session()).with(csrf()).contentType("application/json")
                        .content(observationJson("Second correction", "2025-01-01", "2027-01-01",
                                sourceId, originalId, "Duplicate correction")))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("OBSERVATION_ALREADY_SUPERSEDED"));
        long otherRecordObservation = createObservation(manager, otherRecordId, "OTHER", null, null, null, null, null);
        mvc.perform(post("/api/protection-records/{recordId}/observations", recordId)
                        .session(manager.session()).with(csrf()).contentType("application/json")
                        .content(observationJson("Cross-record correction", null, null, null,
                                otherRecordObservation, "Wrong record")))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("INVALID_OBSERVATION_CORRECTION"));
    }

    @Test
    void currentObservationReturnsEmptyVerifiedAndSupersessionAwareResults() throws Exception {
        UserSession manager = userWithRole("IP_MANAGER");
        long recordId = createProtectionRecord(manager, "current-empty-" + UUID.randomUUID(), "Current empty");

        mvc.perform(get("/api/protection-records/{recordId}/observations/current", recordId)
                        .session(manager.session()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.current").value(nullValue()))
                .andExpect(jsonPath("$.competing.length()").value(0))
                .andExpect(jsonPath("$.conflict").value(false))
                .andExpect(jsonPath("$.meetsThreshold").value(false))
                .andExpect(jsonPath("$.disclaimer").value(DISCLAIMER));

        long originalId = createObservation(manager, recordId, "ACTIVE", "2025-01-01", "2027-01-01",
                null, null, null);
        long correctionId = createObservation(manager, recordId, "ACTIVE", "2025-01-01", "2027-01-01",
                null, originalId, "Correction supersedes original");
        setObservationStateAndTimes(originalId, "VERIFIED", "2026-01-01T00:00:00Z", "2026-01-01T00:00:00Z");
        setObservationStateAndTimes(correctionId, "VERIFIED", "2026-02-01T00:00:00Z", "2026-02-01T00:00:00Z");

        mvc.perform(get("/api/protection-records/{recordId}/observations/current", recordId)
                        .session(manager.session()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.current.id").value(correctionId))
                .andExpect(jsonPath("$.current.verificationState").value("VERIFIED"))
                .andExpect(jsonPath("$.current.disclaimer").value(DISCLAIMER))
                .andExpect(jsonPath("$.competing.length()").value(0))
                .andExpect(jsonPath("$.conflict").value(false))
                .andExpect(jsonPath("$.meetsThreshold").value(true));
    }

    @Test
    void currentObservationFlagsDifferentValuesButNotMatchingValues() throws Exception {
        UserSession manager = userWithRole("IP_MANAGER");
        long differentRecordId = createProtectionRecord(manager, "current-conflict-" + UUID.randomUUID(), "Conflict");
        long olderId = createObservation(manager, differentRecordId, "ACTIVE", "2025-01-01", "2027-01-01",
                null, null, null);
        long newerId = createObservation(manager, differentRecordId, "EXPIRED", "2025-01-01", "2027-01-01",
                null, null, null);
        setObservationStateAndTimes(olderId, "VERIFIED", "2026-01-01T00:00:00Z", "2026-01-01T00:00:00Z");
        setObservationStateAndTimes(newerId, "VERIFIED", "2026-02-01T00:00:00Z", "2026-02-01T00:00:00Z");

        mvc.perform(get("/api/protection-records/{recordId}/observations/current", differentRecordId)
                        .session(manager.session()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.current.id").value(newerId))
                .andExpect(jsonPath("$.competing.length()").value(1))
                .andExpect(jsonPath("$.competing[0].id").value(olderId))
                .andExpect(jsonPath("$.conflict").value(true))
                .andExpect(jsonPath("$.meetsThreshold").value(true));

        long sameRecordId = createProtectionRecord(manager, "current-same-" + UUID.randomUUID(), "Same values");
        long sameOlderId = createObservation(manager, sameRecordId, "ACTIVE", "2025-01-01", "2027-01-01",
                null, null, null);
        long sameNewerId = createObservation(manager, sameRecordId, "ACTIVE", "2025-01-01", "2027-01-01",
                null, null, null);
        setObservationStateAndTimes(sameOlderId, "VERIFIED", "2026-01-01T00:00:00Z", "2026-01-01T00:00:00Z");
        setObservationStateAndTimes(sameNewerId, "VERIFIED", "2026-02-01T00:00:00Z", "2026-02-01T00:00:00Z");

        mvc.perform(get("/api/protection-records/{recordId}/observations/current", sameRecordId)
                        .session(manager.session()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.current.id").value(sameNewerId))
                .andExpect(jsonPath("$.competing.length()").value(0))
                .andExpect(jsonPath("$.conflict").value(false))
                .andExpect(jsonPath("$.meetsThreshold").value(true));
    }

    @Test
    void currentObservationAppliesThresholdFallbackAndExcludesRejectedFromQualification() throws Exception {
        UserSession manager = userWithRole("IP_MANAGER");
        long thresholdRecordId = createProtectionRecord(manager, "current-threshold-" + UUID.randomUUID(), "Threshold");
        long verifiedId = createObservation(manager, thresholdRecordId, "VERIFIED_VALUE", null, null,
                null, null, null);
        long pendingId = createObservation(manager, thresholdRecordId, "PENDING_VALUE", null, null,
                null, null, null);
        long rejectedId = createObservation(manager, thresholdRecordId, "REJECTED_VALUE", null, null,
                null, null, null);
        setObservationStateAndTimes(verifiedId, "VERIFIED", "2026-01-01T00:00:00Z", "2026-01-01T00:00:00Z");
        setObservationStateAndTimes(pendingId, "PENDING_REVIEW", "2026-03-01T00:00:00Z", "2026-03-01T00:00:00Z");
        setObservationStateAndTimes(rejectedId, "REJECTED", "2026-04-01T00:00:00Z", "2026-04-01T00:00:00Z");

        mvc.perform(get("/api/protection-records/{recordId}/observations/current", thresholdRecordId)
                        .session(manager.session()).param("threshold", "PENDING_REVIEW"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.current.id").value(pendingId))
                .andExpect(jsonPath("$.current.verificationState").value("PENDING_REVIEW"))
                .andExpect(jsonPath("$.competing.length()").value(1))
                .andExpect(jsonPath("$.competing[0].id").value(verifiedId))
                .andExpect(jsonPath("$.conflict").value(true))
                .andExpect(jsonPath("$.meetsThreshold").value(true));

        long fallbackRecordId = createProtectionRecord(manager, "current-fallback-" + UUID.randomUUID(), "Fallback");
        long fallbackOlderId = createObservation(manager, fallbackRecordId, "OLDER", null, null,
                null, null, null);
        long fallbackNewerId = createObservation(manager, fallbackRecordId, "NEWER", null, null,
                null, null, null);
        setObservationStateAndTimes(fallbackOlderId, "UNVERIFIED", "2026-01-01T00:00:00Z", "2026-01-01T00:00:00Z");
        setObservationStateAndTimes(fallbackNewerId, "UNVERIFIED", "2026-02-01T00:00:00Z", "2026-02-01T00:00:00Z");

        mvc.perform(get("/api/protection-records/{recordId}/observations/current", fallbackRecordId)
                        .session(manager.session()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.current.id").value(fallbackNewerId))
                .andExpect(jsonPath("$.current.verificationState").value("UNVERIFIED"))
                .andExpect(jsonPath("$.competing.length()").value(0))
                .andExpect(jsonPath("$.conflict").value(false))
                .andExpect(jsonPath("$.meetsThreshold").value(false));

        long rejectedRecordId = createProtectionRecord(manager, "current-rejected-" + UUID.randomUUID(), "Rejected");
        long verifiedNotNewestId = createObservation(manager, rejectedRecordId, "VERIFIED", null, null,
                null, null, null);
        createObservation(manager, rejectedRecordId, "REJECTED", null, null, null, null, null);
        setObservationStateAndTimes(verifiedNotNewestId, "VERIFIED", "2026-01-01T00:00:00Z", "2026-01-01T00:00:00Z");
        mvc.perform(get("/api/protection-records/{recordId}/observations/current", rejectedRecordId)
                        .session(manager.session()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.current.id").value(verifiedNotNewestId))
                .andExpect(jsonPath("$.current.verificationState").value("VERIFIED"))
                .andExpect(jsonPath("$.meetsThreshold").value(true));
    }

    @Test
    void currentObservationUsesAllThreeOrderingKeysAndEnforcesRecordReadScope() throws Exception {
        UserSession admin = userWithRole("IP_MANAGER");
        long recordId = createProtectionRecord(admin, "current-order-" + UUID.randomUUID(), "Ordering");
        long observedTieOlderRecordedId = createObservation(admin, recordId, "OBSERVED_TIE_OLDER_RECORDED", null, null,
                null, null, null);
        long recordedTieLowerId = createObservation(admin, recordId, "RECORDED_TIE_LOWER_ID", null, null,
                null, null, null);
        long recordedTieHigherId = createObservation(admin, recordId, "RECORDED_TIE_HIGHER_ID", null, null,
                null, null, null);
        long newestObservedId = createObservation(admin, recordId, "NEWEST_OBSERVED", null, null,
                null, null, null);
        setObservationStateAndTimes(observedTieOlderRecordedId, "VERIFIED", "2026-06-01T00:00:00Z", "2026-05-01T00:00:00Z");
        setObservationStateAndTimes(recordedTieLowerId, "VERIFIED", "2026-06-01T00:00:00Z", "2026-05-02T00:00:00Z");
        setObservationStateAndTimes(recordedTieHigherId, "VERIFIED", "2026-06-01T00:00:00Z", "2026-05-02T00:00:00Z");
        setObservationStateAndTimes(newestObservedId, "VERIFIED", "2026-07-01T00:00:00Z", "2026-04-01T00:00:00Z");

        mvc.perform(get("/api/protection-records/{recordId}/observations/current", recordId)
                        .session(admin.session()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.current.id").value(newestObservedId))
                .andExpect(jsonPath("$.competing[0].id").value(recordedTieHigherId))
                .andExpect(jsonPath("$.competing[1].id").value(recordedTieLowerId))
                .andExpect(jsonPath("$.competing[2].id").value(observedTieOlderRecordedId))
                .andExpect(jsonPath("$.conflict").value(true));

        long productId = createProduct(admin);
        long otherProductId = createProduct(admin);
        long portfolioId = createPortfolioFor(productId, admin.id());
        long protectedRecordId = createProtectionRecord(admin, "current-scoped-" + UUID.randomUUID(), "Scoped");
        createAssociation(admin, protectedRecordId, otherProductId, null, "SAME_PRODUCT", "CONFIRMED");
        UserSession scopedUser = userWithPortfolioRole("IP_ANALYST", portfolioId, admin.id());
        mvc.perform(get("/api/protection-records/{recordId}/observations/current", protectedRecordId)
                        .session(scopedUser.session()))
                .andExpect(status().isForbidden());
    }

    private void setObservationStateAndTimes(long observationId, String state, String observedAt, String recordedAt) {
        jdbc.update("UPDATE protection_observation SET verification_state=?,observed_at=?,recorded_at=? " +
                        "WHERE protection_observation_id=?",
                state, Timestamp.from(Instant.parse(observedAt)), Timestamp.from(Instant.parse(recordedAt)), observationId);
    }

    @Test
    void serviceAndDomainRejectInvalidDecisionsAndDecisionsOutsidePendingReview() throws Exception {
        UserSession manager = userWithRole("IP_MANAGER");
        long recordId = createProtectionRecord(manager, "decision-" + UUID.randomUUID(), "Decision record");
        long observationId = createObservation(manager, recordId, "ACTIVE", null, null, null, null, null);
        Authentication verifier = directAuthentication(manager, "VERIFY", "CREATE_EDIT");

        assertThatThrownBy(() -> observationService.decide(observationId, "VERIFIED", verifier))
                .isInstanceOf(Conflict.class).hasMessageContaining("Only PENDING_REVIEW");

        observationService.submit(observationId, verifier);
        for (String invalidDecision : new String[]{null, "CONFIRMED", "PENDING_REVIEW", "verified"}) {
            assertThatThrownBy(() -> observationService.decide(observationId, invalidDecision, verifier))
                    .as("service rejects decision %s", invalidDecision)
                    .isInstanceOf(Conflict.class).hasMessageContaining("VERIFIED or REJECTED");
        }
        assertThat(jdbc.queryForObject("SELECT verification_state FROM protection_observation " +
                "WHERE protection_observation_id=?", String.class, observationId)).isEqualTo("PENDING_REVIEW");
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM audit_event WHERE entity_type=? " +
                        "AND entity_id=? AND action=?", Integer.class, "PROTECTION_OBSERVATION", observationId,
                "PROTECTION_OBSERVATION_DECIDED")).isZero();

        ProtectionObservation entity = new ProtectionObservation(1L, "ACTIVE", null, null, null, null,
                Instant.now(), Instant.now(), manager.id(), null, null);
        assertThatThrownBy(() -> entity.decide("VERIFIED", manager.id(), Instant.now()))
                .isInstanceOf(IllegalStateException.class);
        entity.submit();
        for (String invalidDecision : new String[]{null, "CONFIRMED", "PENDING_REVIEW", "verified"}) {
            assertThatThrownBy(() -> entity.decide(invalidDecision, manager.id(), Instant.now()))
                    .as("entity rejects decision %s", invalidDecision)
                    .isInstanceOf(IllegalArgumentException.class);
        }
        assertThat(entity.getVerificationState()).isEqualTo("PENDING_REVIEW");
        entity.decide("REJECTED", manager.id(), Instant.now());
        assertThat(entity.getVerificationState()).isEqualTo("REJECTED");

        var rejected = observationService.decide(observationId, "REJECTED", verifier);
        assertThat(rejected.verificationState()).isEqualTo("REJECTED");
        assertAudit("PROTECTION_OBSERVATION", observationId, "PROTECTION_OBSERVATION_DECIDED", manager.id());
    }

    @Test
    void concurrentVerificationDecisionsAllowOnlyOneSuccess() throws Exception {
        UserSession manager = userWithRole("IP_MANAGER");
        long recordId = createProtectionRecord(manager, "concurrent-decision-" + UUID.randomUUID(),
                "Concurrent decision record");
        long observationId = createObservation(manager, recordId, "ACTIVE", null, null, null, null, null);
        Authentication verifier = directAuthentication(manager, "VERIFY", "CREATE_EDIT");
        observationService.submit(observationId, verifier);

        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            Future<Boolean> verified = executor.submit(() -> attemptDecision(observationId, "VERIFIED", verifier,
                    ready, start));
            Future<Boolean> rejected = executor.submit(() -> attemptDecision(observationId, "REJECTED", verifier,
                    ready, start));
            assertThat(ready.await(10, TimeUnit.SECONDS)).isTrue();
            start.countDown();

            boolean verifiedSucceeded = verified.get(30, TimeUnit.SECONDS);
            boolean rejectedSucceeded = rejected.get(30, TimeUnit.SECONDS);
            assertThat((verifiedSucceeded ? 1 : 0) + (rejectedSucceeded ? 1 : 0)).isEqualTo(1);
            String finalState = jdbc.queryForObject("SELECT verification_state FROM protection_observation " +
                    "WHERE protection_observation_id=?", String.class, observationId);
            assertThat(finalState).isIn("VERIFIED", "REJECTED");
            assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM audit_event WHERE entity_type=? " +
                            "AND entity_id=? AND action=?", Integer.class, "PROTECTION_OBSERVATION", observationId,
                    "PROTECTION_OBSERVATION_DECIDED")).isEqualTo(1);
        } finally {
            start.countDown();
            executor.shutdownNow();
            assertThat(executor.awaitTermination(10, TimeUnit.SECONDS)).isTrue();
        }
    }

    @Test
    void auditInsertFailureRollsBackProtectionRecordCreation() throws Exception {
        UserSession user = userWithRole("IP_MANAGER");
        String externalIdentifier = "rollback-" + UUID.randomUUID();
        String trigger = "fail_protection_audit_" + UUID.randomUUID().toString().replace("-", "");
        jdbc.execute("CREATE TRIGGER " + trigger + " BEFORE INSERT ON audit_event FOR EACH ROW " +
                "SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='forced audit failure'");
        try {
            mvc.perform(post("/api/protection-records").session(user.session()).with(csrf())
                            .contentType("application/json")
                            .content(recordJson(externalIdentifier, "Rollback record", "Illustrative authority")))
                    .andExpect(status().is5xxServerError());
            assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM protection_record WHERE external_identifier=?",
                    Integer.class, externalIdentifier)).isZero();
        } finally {
            jdbc.execute("DROP TRIGGER " + trigger);
        }
    }

    @Test
    void portfolioScopedProtectionListsAndObservationRoutesRequireParentAccess() throws Exception {
        UserSession admin = userWithRole("IP_MANAGER");
        long productA = createProduct(admin);
        long productB = createProduct(admin);
        long portfolioA = createPortfolioFor(productA, admin.id());
        long portfolioB = createPortfolioFor(productB, admin.id());
        long recordA = createProtectionRecord(admin, "scope-A-" + UUID.randomUUID(), "Scoped A");
        long recordB = createProtectionRecord(admin, "scope-B-" + UUID.randomUUID(), "Scoped B");
        createAssociation(admin, recordA, productA, null, "SAME_PRODUCT", "CONFIRMED");
        createAssociation(admin, recordB, productB, null, "SAME_PRODUCT", "CONFIRMED");
        long observationA = createObservation(admin, recordA, "ACTIVE", null, null, null, null, null);
        long observationB = createObservation(admin, recordB, "ACTIVE", null, null, null, null, null);
        UserSession scoped = userWithPortfolioRole("IP_ANALYST", portfolioA, admin.id());

        mvc.perform(get("/api/protection-records?page=0&size=50&productId={productId}", productA).session(scoped.session()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].id").value(recordA));
        mvc.perform(get("/api/protection-records?page=0&size=50&productId={productId}", productB).session(scoped.session()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(0));
        mvc.perform(get("/api/protection-records?page=0&size=50&productId={productId}", productB).session(admin.session()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].id").value(recordB));
        mvc.perform(get("/api/protection-records/{id}", recordA).session(scoped.session()))
                .andExpect(status().isOk());
        mvc.perform(get("/api/protection-records/{id}/observations", recordA).session(scoped.session()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].id").value(observationA));
        mvc.perform(get("/api/protection-records/{id}", recordB).session(scoped.session()))
                .andExpect(status().isForbidden());

        mvc.perform(get("/api/protection-records/{id}/observations", recordB).session(scoped.session()))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/verify/protection-observations/{id}", observationB).session(admin.session()))
                .andExpect(status().isOk());
        mvc.perform(get("/api/verify/protection-observations/{id}", observationB).session(scoped.session()))
                .andExpect(status().isForbidden());
        mvc.perform(post("/api/verify/protection-observations/{id}/submit", observationB)
                .session(scoped.session()).with(csrf())).andExpect(status().isForbidden());
        mvc.perform(post("/api/verify/protection-observations/{id}/decision", observationB)
                .session(scoped.session()).with(csrf()).contentType("application/json")
                .content("{\"decision\":\"VERIFIED\"}")).andExpect(status().isForbidden());
        mvc.perform(post("/api/protection-records/{id}/observations", recordB).session(scoped.session()).with(csrf())
                .contentType("application/json").content(observationJson("CORRECTED", null, null, null,
                        observationB, "Correction"))).andExpect(status().isForbidden());
        assertThat(jdbc.queryForObject("SELECT verification_state FROM protection_observation WHERE protection_observation_id=?",
                String.class, observationB)).isEqualTo("UNVERIFIED");
    }

    private long createPortfolioFor(long productId, long actorId) {
        String name = "Portfolio " + UUID.randomUUID();
        jdbc.update("INSERT INTO portfolio(name,status,created_by_user_id) VALUES (?,'ACTIVE',?)", name, actorId);
        long portfolioId = jdbc.queryForObject("SELECT portfolio_id FROM portfolio WHERE name=?", Long.class, name);
        jdbc.update("INSERT INTO portfolio_product(portfolio_id,product_id,added_by_user_id) VALUES (?,?,?)",
                portfolioId, productId, actorId);
        return portfolioId;
    }

    private UserSession userWithPortfolioRole(String roleKey, long portfolioId, long grantedBy) throws Exception {
        String suffix = UUID.randomUUID().toString();
        String email = "protection-scoped-" + suffix + "@example.invalid";
        String password = "password-" + suffix;
        String displayName = "Scoped Protection User " + suffix;
        jdbc.update("INSERT INTO app_user(email,password_hash,display_name,account_status) VALUES (?,?,?,'ACTIVE')",
                email, passwordEncoder.encode(password), displayName);
        long userId = jdbc.queryForObject("SELECT user_id FROM app_user WHERE email=?", Long.class, email);
        long roleId = jdbc.queryForObject("SELECT role_id FROM role WHERE role_key=?", Long.class, roleKey);
        jdbc.update("INSERT INTO user_role_assignment(user_id,role_id,portfolio_id,scope_type,granted_by_user_id) " +
                "VALUES (?,?,?,'PORTFOLIO',?)", userId, roleId, portfolioId, grantedBy);
        MvcResult login = mvc.perform(post("/api/auth/login").with(csrf()).contentType("application/json")
                        .content("{\"email\":\"" + email + "\",\"password\":\"" + password + "\"}"))
                .andExpect(status().isOk()).andReturn();
        return new UserSession(userId, displayName, (MockHttpSession) login.getRequest().getSession(false));
    }

    private void assertColumns(String table, String... expectedColumns) {
        assertThat(jdbc.queryForList("SELECT column_name FROM information_schema.columns " +
                "WHERE table_schema=DATABASE() AND table_name=? ORDER BY ordinal_position", String.class, table))
                .containsExactly(expectedColumns);
    }

    private UserSession userWithRole(String roleKey) throws Exception {
        String suffix = UUID.randomUUID().toString();
        String email = "protection-test-" + suffix + "@example.invalid";
        String password = "password-" + suffix;
        String displayName = "Protection User " + suffix;
        jdbc.update("INSERT INTO app_user(email,password_hash,display_name,account_status) VALUES (?,?,?,'ACTIVE')",
                email, passwordEncoder.encode(password), displayName);
        long userId = jdbc.queryForObject("SELECT user_id FROM app_user WHERE email=?", Long.class, email);
        long roleId = jdbc.queryForObject("SELECT role_id FROM role WHERE role_key=?", Long.class, roleKey);
        jdbc.update("INSERT INTO user_role_assignment(user_id,role_id,scope_type,granted_by_user_id) " +
                "VALUES (?,?,'GLOBAL',?)", userId, roleId, userId);
        MvcResult login = mvc.perform(post("/api/auth/login").with(csrf()).contentType("application/json")
                        .content("{\"email\":\"" + email + "\",\"password\":\"" + password + "\"}"))
                .andExpect(status().isOk()).andReturn();
        return new UserSession(userId, displayName, (MockHttpSession) login.getRequest().getSession(false));
    }

    private long createProduct(UserSession user) throws Exception {
        String suffix = UUID.randomUUID().toString();
        MvcResult result = mvc.perform(post("/api/products").session(user.session()).with(csrf())
                        .contentType("application/json")
                        .content("{\"productCode\":\"PC-" + suffix + "\",\"name\":\"Product " + suffix + "\"}"))
                .andExpect(status().isCreated()).andReturn();
        return id(result);
    }

    private long createProtectionRecord(UserSession user, String externalIdentifier, String title) throws Exception {
        MvcResult result = mvc.perform(post("/api/protection-records").session(user.session()).with(csrf())
                        .contentType("application/json")
                        .content(recordJson(externalIdentifier, title, "Illustrative authority")))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.disclaimer").value(DISCLAIMER)).andReturn();
        long id = id(result);
        assertAudit("PROTECTION_RECORD", id, "PROTECTION_RECORD_CREATED", user.id());
        return id;
    }

    private long createSource(UserSession user) throws Exception {
        String sourceName = "Protection source " + UUID.randomUUID();
        MvcResult result = mvc.perform(post("/api/source-references").session(user.session()).with(csrf())
                        .contentType("application/json")
                        .content("{\"sourceName\":\"" + sourceName + "\",\"sourceType\":\"PUBLICATION\"}"))
                .andExpect(status().isCreated()).andReturn();
        return id(result);
    }

    private void createAssociation(UserSession user, long recordId, long productId, Long sourceId,
                                   String basis, String reviewState) throws Exception {
        mvc.perform(post("/api/protection-records/{recordId}/products/{productId}", recordId, productId)
                        .session(user.session()).with(csrf()).contentType("application/json")
                        .content(associationJson(basis, sourceId, reviewState)))
                .andExpect(status().isCreated());
    }

    private long createObservation(UserSession user, long recordId, String reportedStatus,
            String startDate, String endDate, Long sourceId, Long supersedesId, String correctionReason) throws Exception {
        MvcResult result = mvc.perform(post("/api/protection-records/{recordId}/observations", recordId)
                        .session(user.session()).with(csrf()).contentType("application/json")
                        .content(observationJson(reportedStatus, startDate, endDate, sourceId,
                                supersedesId, correctionReason)))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.verificationState").value("UNVERIFIED"))
                .andExpect(jsonPath("$.disclaimer").value(DISCLAIMER)).andReturn();
        return id(result);
    }

    private String recordJson(String externalIdentifier, String title, String authority) {
        return "{\"jurisdictionCode\":\"US\",\"protectionTypeCode\":\"US_REGULATORY_EXCLUSIVITY\"," +
                "\"externalIdentifier\":\"" + externalIdentifier + "\",\"title\":\"" + title +
                "\",\"authority\":\"" + authority + "\"}";
    }

    private String associationJson(String basis, Long sourceId, String reviewState) {
        String source = sourceId == null ? "null" : sourceId.toString();
        return "{\"associationBasis\":\"" + basis + "\",\"sourceReferenceId\":" + source +
                ",\"reviewState\":\"" + reviewState + "\"}";
    }

    private String observationJson(String reportedStatus, String startDate, String endDate, Long sourceId,
                                   Long supersedesId, String correctionReason) {
        StringBuilder json = new StringBuilder("{\"reportedStatus\":\"").append(reportedStatus)
                .append("\",\"observedAt\":\"").append(Instant.now().minusSeconds(30)).append('"');
        if (startDate != null) json.append(",\"startDate\":\"").append(startDate).append('"');
        if (endDate != null) json.append(",\"endDate\":\"").append(endDate).append('"');
        if (sourceId != null) json.append(",\"sourceReferenceId\":").append(sourceId);
        if (supersedesId != null) json.append(",\"supersedesObservationId\":").append(supersedesId);
        if (correctionReason != null) json.append(",\"correctionReason\":\"").append(correctionReason).append('"');
        return json.append('}').toString();
    }

    private long id(MvcResult result) throws Exception {
        return Long.parseLong(JsonPath.read(result.getResponse().getContentAsString(), "$.id").toString());
    }

    private void assertAudit(String entityType, long entityId, String action, long actorId) {
        Integer count = jdbc.queryForObject("SELECT COUNT(*) FROM audit_event " +
                        "WHERE entity_type=? AND entity_id=? AND action=? AND actor_user_id=?",
                Integer.class, entityType, entityId, action, actorId);
        assertThat(count).isEqualTo(1);
    }

    private void assertAssociationAudit(String action, long actorId, long protectionRecordId, long productId,
                                        long sourceReferenceId, String beforeBasis, String beforeReviewState,
                                        String afterBasis, String afterReviewState) {
        var rows = jdbc.query("SELECT actor_user_id,entity_type,entity_id," +
                        "JSON_UNQUOTE(JSON_EXTRACT(before_json,'$.protectionRecordId'))," +
                        "JSON_UNQUOTE(JSON_EXTRACT(before_json,'$.productId'))," +
                        "JSON_UNQUOTE(JSON_EXTRACT(before_json,'$.associationBasis'))," +
                        "JSON_UNQUOTE(JSON_EXTRACT(before_json,'$.sourceReferenceId'))," +
                        "JSON_UNQUOTE(JSON_EXTRACT(before_json,'$.reviewState'))," +
                        "JSON_UNQUOTE(JSON_EXTRACT(before_json,'$.createdAt'))," +
                        "JSON_UNQUOTE(JSON_EXTRACT(after_json,'$.protectionRecordId'))," +
                        "JSON_UNQUOTE(JSON_EXTRACT(after_json,'$.productId'))," +
                        "JSON_UNQUOTE(JSON_EXTRACT(after_json,'$.associationBasis'))," +
                        "JSON_UNQUOTE(JSON_EXTRACT(after_json,'$.sourceReferenceId'))," +
                        "JSON_UNQUOTE(JSON_EXTRACT(after_json,'$.reviewState'))," +
                        "JSON_UNQUOTE(JSON_EXTRACT(after_json,'$.createdAt')) " +
                        "FROM audit_event WHERE entity_type=? AND entity_id=? AND action=? " +
                        "AND (CAST(JSON_UNQUOTE(JSON_EXTRACT(before_json,'$.productId')) AS UNSIGNED)=? " +
                        "OR CAST(JSON_UNQUOTE(JSON_EXTRACT(after_json,'$.productId')) AS UNSIGNED)=?)",
                (rs, row) -> new Object[]{rs.getLong(1), rs.getString(2), rs.getLong(3),
                        rs.getString(4), rs.getString(5), rs.getString(6), rs.getString(7), rs.getString(8),
                        rs.getString(9), rs.getString(10), rs.getString(11), rs.getString(12), rs.getString(13),
                        rs.getString(14), rs.getString(15)},
                "PROTECTION_RECORD", protectionRecordId, action, productId, productId);
        assertThat(rows).hasSize(1);
        assertThat(rows.getFirst()[0]).isEqualTo(actorId);
        assertThat(rows.getFirst()[1]).isEqualTo("PROTECTION_RECORD");
        assertThat(rows.getFirst()[2]).isEqualTo(protectionRecordId);
        assertAssociationSnapshot(rows.getFirst(), true, beforeBasis, beforeReviewState, sourceReferenceId,
                protectionRecordId, productId);
        assertAssociationSnapshot(rows.getFirst(), false, afterBasis, afterReviewState, sourceReferenceId,
                protectionRecordId, productId);
    }

    private void assertAssociationSnapshot(Object[] row, boolean before, String expectedBasis,
                                           String expectedReviewState, long expectedSourceReferenceId,
                                           long expectedRecordId, long expectedProductId) {
        int offset = before ? 3 : 9;
        if (expectedBasis == null) {
            assertThat(row[offset]).isNull();
            assertThat(row[offset + 1]).isNull();
            assertThat(row[offset + 2]).isNull();
            assertThat(row[offset + 3]).isNull();
            assertThat(row[offset + 4]).isNull();
            assertThat(row[offset + 5]).isNull();
            return;
        }
        assertThat(row[offset]).isEqualTo(Long.toString(expectedRecordId));
        assertThat(row[offset + 1]).isEqualTo(Long.toString(expectedProductId));
        assertThat(row[offset + 2]).isEqualTo(expectedBasis);
        assertThat(row[offset + 3]).isEqualTo(Long.toString(expectedSourceReferenceId));
        assertThat(row[offset + 4]).isEqualTo(expectedReviewState);
        assertThat(row[offset + 5]).isNotNull();
    }

    private Authentication directAuthentication(UserSession user, String... permissions) {
        String email = jdbc.queryForObject("SELECT email FROM app_user WHERE user_id=?", String.class, user.id());
        return new UsernamePasswordAuthenticationToken(email, null,
                java.util.Arrays.stream(permissions).map(SimpleGrantedAuthority::new).toList());
    }

    private boolean attemptDecision(long observationId, String decision, Authentication authentication,
                                    CountDownLatch ready, CountDownLatch start) throws InterruptedException {
        ready.countDown();
        if (!start.await(10, TimeUnit.SECONDS)) throw new IllegalStateException("Concurrent decision start timed out.");
        try {
            observationService.decide(observationId, decision, authentication);
            return true;
        } catch (Conflict expected) {
            return false;
        }
    }

    private record UserSession(long id, String displayName, MockHttpSession session) { }
}
