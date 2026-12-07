package com.ipguard.product;

import com.ipguard.product.api.AssociationDisclaimer;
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
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@Testcontainers
@SpringBootTest
@AutoConfigureMockMvc
class ProductPatentAssociationIntegrationTest {
    private static final String BOOTSTRAP_EMAIL = "product-patent-bootstrap@example.invalid";
    private static final String BOOTSTRAP_PASSWORD = "product-patent-bootstrap-password";

    @Container
    static final MySQLContainer<?> MYSQL = new MySQLContainer<>("mysql:8.4")
            .withDatabaseName("ipguard_product_patent_test").withUsername("product_patent_test").withPassword("product_patent_test")
            .withCommand("--log-bin-trust-function-creators=1");

    @DynamicPropertySource
    static void database(DynamicPropertyRegistry properties) {
        properties.add("spring.datasource.url", MYSQL::getJdbcUrl);
        properties.add("spring.datasource.username", MYSQL::getUsername);
        properties.add("spring.datasource.password", MYSQL::getPassword);
        properties.add("BOOTSTRAP_ADMIN_EMAIL", () -> BOOTSTRAP_EMAIL);
        properties.add("BOOTSTRAP_ADMIN_DISPLAY_NAME", () -> "Association Bootstrap");
        properties.add("BOOTSTRAP_ADMIN_PASSWORD", () -> BOOTSTRAP_PASSWORD);
    }

    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;
    @Autowired PasswordEncoder passwordEncoder;

    @Test
    void disclaimerConstantMatchesRequiredTextExactly() {
        assertThat(AssociationDisclaimer.TEXT).isEqualTo("Planning information only — not legal advice or launch clearance. " +
                "Patent expiry, regulatory exclusivity, and product associations do not establish a right to launch. " +
                "Obtain qualified legal review.");
    }

    @Test
    void creationNormalizesTypeStartsPendingAndAuditsSafeSnapshots() throws Exception {
        User analyst = user("IP_ANALYST");
        long productId = createProduct(analyst, "Create");
        long patentId = createPatent(analyst, "Create");
        long sourceId = createSource(analyst, "Create");
        String rationale = "For portfolio organization";

        MvcResult created = mvc.perform(post("/api/products/{productId}/patents", productId)
                        .session(analyst.session()).with(csrf()).contentType("application/json")
                        .content(createJson(patentId, "  formulation  ", rationale, sourceId)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.associationType").value("FORMULATION"))
                .andExpect(jsonPath("$.reviewState").value("PENDING_REVIEW"))
                .andExpect(jsonPath("$.sourceReference.id").value(sourceId))
                .andExpect(jsonPath("$.createdBy").value(analyst.displayName()))
                .andExpect(jsonPath("$.disclaimer").value(AssociationDisclaimer.TEXT)).andReturn();
        long associationId = id(created);
        assertAudit(associationId, "PRODUCT_PATENT_ASSOCIATION_CREATED", analyst.id(), false, true,
                null, "PENDING_REVIEW");
    }

    @Test
    void duplicateAssociationReturnsConflictWithoutReusingTheExistingRow() throws Exception {
        User analyst = user("IP_ANALYST");
        long productId = createProduct(analyst, "Duplicate");
        long patentId = createPatent(analyst, "Duplicate");
        createAssociation(analyst, productId, patentId, "  dosage  ", null, null);
        mvc.perform(post("/api/products/{productId}/patents", productId).session(analyst.session()).with(csrf())
                        .contentType("application/json").content(createJson(patentId, "DOSAGE", "Second", null)))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("DUPLICATE_ASSOCIATION"));
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM product_patent WHERE product_id=? AND patent_id=?",
                Integer.class, productId, patentId)).isEqualTo(1);
    }

    @Test
    void archivedProductsAndPatentsCannotReceiveAssociations() throws Exception {
        User analyst = user("IP_ANALYST");
        long productA = createProduct(analyst, "Archived product");
        long patentA = createPatent(analyst, "Active patent");
        mvc.perform(post("/api/products/{id}/archive", productA).session(analyst.session()).with(csrf()))
                .andExpect(status().isOk());
        mvc.perform(post("/api/products/{productId}/patents", productA).session(analyst.session()).with(csrf())
                        .contentType("application/json").content(createJson(patentA, "TYPE_A", null, null)))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("ARCHIVED_RECORD"));

        long productB = createProduct(analyst, "Active product");
        long patentB = createPatent(analyst, "Archived patent");
        mvc.perform(post("/api/patents/{id}/archive", patentB).session(analyst.session()).with(csrf()))
                .andExpect(status().isOk());
        mvc.perform(post("/api/products/{productId}/patents", productB).session(analyst.session()).with(csrf())
                        .contentType("application/json").content(createJson(patentB, "TYPE_B", null, null)))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("ARCHIVED_RECORD"));
    }

    @Test
    void listingsArePagedFromBothSidesAndRespectArchivedVisibility() throws Exception {
        User analyst = user("IP_ANALYST");
        long productId = createProduct(analyst, "Listing");
        long patentId = createPatent(analyst, "Listing");
        createAssociation(analyst, productId, patentId, "TYPE_A", "A rationale", null);
        createAssociation(analyst, productId, patentId, "TYPE_B", "B rationale", null);

        mvc.perform(get("/api/products/{id}/patents", productId).session(analyst.session()).param("size", "1"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.content.length()").value(1))
                .andExpect(jsonPath("$.pageNumber").value(0)).andExpect(jsonPath("$.pageSize").value(1))
                .andExpect(jsonPath("$.totalElements").value(2)).andExpect(jsonPath("$.totalPages").value(2))
                .andExpect(jsonPath("$.content[0].patentId").value(patentId))
                .andExpect(jsonPath("$.content[0].productCode").exists())
                .andExpect(jsonPath("$.content[0].createdAt").exists())
                .andExpect(jsonPath("$.content[0].disclaimer").value(AssociationDisclaimer.TEXT))
                .andExpect(jsonPath("$.disclaimer").value(AssociationDisclaimer.TEXT));
        mvc.perform(get("/api/patents/{id}/products", patentId).session(analyst.session()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.content.length()").value(2))
                .andExpect(jsonPath("$.content[0].productId").value(productId))
                .andExpect(jsonPath("$.content[0].patentTitle").exists())
                .andExpect(jsonPath("$.content[0].disclaimer").value(AssociationDisclaimer.TEXT));

        long firstAssociationId = jdbc.queryForObject("SELECT MIN(product_patent_id) FROM product_patent WHERE product_id=?",
                Long.class, productId);
        mvc.perform(get("/api/product-patent-associations/{id}", firstAssociationId).session(analyst.session()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.disclaimer").value(AssociationDisclaimer.TEXT));

        mvc.perform(post("/api/products/{id}/archive", productId).session(analyst.session()).with(csrf()))
                .andExpect(status().isOk());
        mvc.perform(get("/api/products/{id}/patents", productId).session(analyst.session()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(0));
        mvc.perform(get("/api/patents/{id}/products", patentId).session(analyst.session()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(0));
        mvc.perform(get("/api/products/{id}/patents", productId).session(analyst.session()).param("includeArchived", "true"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(2))
                .andExpect(jsonPath("$.content[0].productStatus").value("ARCHIVED"));
        mvc.perform(get("/api/patents/{id}/products", patentId).session(analyst.session()).param("includeArchived", "true"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(2));
        mvc.perform(get("/api/product-patent-associations/{id}", firstAssociationId).session(analyst.session()))
                .andExpect(status().isNotFound());
        mvc.perform(get("/api/product-patent-associations/{id}", firstAssociationId).session(analyst.session())
                        .param("includeArchived", "true"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.disclaimer").value(AssociationDisclaimer.TEXT));
    }

    @Test
    void mutableFieldsUpdateWithoutChangingIdentityOrReviewState() throws Exception {
        User reviewer = user("IP_MANAGER");
        long productId = createProduct(reviewer, "Update");
        long patentId = createPatent(reviewer, "Update");
        long sourceA = createSource(reviewer, "Update A");
        long sourceB = createSource(reviewer, "Update B");
        long confirmedId = createAssociation(reviewer, productId, patentId, "TYPE_A", "Before", sourceA);
        long rejectedId = createAssociation(reviewer, productId, patentId, "TYPE_B", "Before rejected", sourceA);
        decide(reviewer, confirmedId, "CONFIRMED").andExpect(status().isOk())
                .andExpect(jsonPath("$.disclaimer").value(AssociationDisclaimer.TEXT));
        decide(reviewer, rejectedId, "REJECTED").andExpect(status().isOk());

        mvc.perform(put("/api/product-patent-associations/{id}", confirmedId).session(reviewer.session()).with(csrf())
                        .contentType("application/json").content("{\"rationale\":\"Updated rationale\",\"sourceReferenceId\":" + sourceB + "}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.rationale").value("Updated rationale"))
                .andExpect(jsonPath("$.sourceReference.id").value(sourceB))
                .andExpect(jsonPath("$.reviewState").value("CONFIRMED"))
                .andExpect(jsonPath("$.disclaimer").value(AssociationDisclaimer.TEXT));
        mvc.perform(put("/api/product-patent-associations/{id}", rejectedId).session(reviewer.session()).with(csrf())
                        .contentType("application/json").content("{\"rationale\":\"Changed after rejection\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.reviewState").value("REJECTED"));
        assertAudit(confirmedId, "PRODUCT_PATENT_ASSOCIATION_UPDATED", reviewer.id(), true, true, "CONFIRMED", "CONFIRMED");
        assertAudit(rejectedId, "PRODUCT_PATENT_ASSOCIATION_UPDATED", reviewer.id(), true, true, "REJECTED", "REJECTED");
        assertAuditText(confirmedId, "PRODUCT_PATENT_ASSOCIATION_UPDATED", "Before", "Updated rationale");

        for (String immutableBody : List.of(
                "{\"associationType\":\"CHANGED\"}",
                "{\"productId\":999}",
                "{\"patentId\":999}",
                "{\"createdByUserId\":999}",
                "{\"reviewState\":\"PENDING_REVIEW\"}")) {
            mvc.perform(put("/api/product-patent-associations/{id}", confirmedId).session(reviewer.session()).with(csrf())
                            .contentType("application/json").content(immutableBody))
                    .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("INVALID_REQUEST"));
        }
        mvc.perform(get("/api/product-patent-associations/{id}", confirmedId).session(reviewer.session()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.reviewState").value("CONFIRMED"));
    }

    @Test
    void reviewWorkflowAllowsOnlyPendingToConfirmedOrRejected() throws Exception {
        User reviewer = user("IP_MANAGER");
        long productId = createProduct(reviewer, "Review");
        long patentId = createPatent(reviewer, "Review");
        long confirmedId = createAssociation(reviewer, productId, patentId, "TYPE_A", null, null);
        long rejectedId = createAssociation(reviewer, productId, patentId, "TYPE_B", null, null);

        decide(reviewer, confirmedId, "CONFIRMED").andExpect(status().isOk())
                .andExpect(jsonPath("$.reviewState").value("CONFIRMED"))
                .andExpect(jsonPath("$.disclaimer").value(AssociationDisclaimer.TEXT));
        decide(reviewer, rejectedId, "REJECTED").andExpect(status().isOk())
                .andExpect(jsonPath("$.reviewState").value("REJECTED"));
        decide(reviewer, confirmedId, "REJECTED").andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("INVALID_REVIEW_TRANSITION"));
        decide(reviewer, rejectedId, "CONFIRMED").andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("INVALID_REVIEW_TRANSITION"));
        assertAudit(confirmedId, "PRODUCT_PATENT_ASSOCIATION_DECIDED", reviewer.id(), true, true,
                "PENDING_REVIEW", "CONFIRMED");
        assertAudit(rejectedId, "PRODUCT_PATENT_ASSOCIATION_DECIDED", reviewer.id(), true, true,
                "PENDING_REVIEW", "REJECTED");
    }

    @Test
    void authorizationAndCsrfUseExistingSecurityRules() throws Exception {
        User analyst = user("IP_ANALYST");
        long productId = createProduct(analyst, "Security");
        long patentId = createPatent(analyst, "Security");
        long associationId = createAssociation(analyst, productId, patentId, "TYPE_A", "Original", null);

        User readOnly = user("EXEC_VIEWER");
        mvc.perform(get("/api/products/{id}/patents", productId).session(readOnly.session()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(1));
        mvc.perform(post("/api/products/{id}/patents", productId).session(readOnly.session()).with(csrf())
                        .contentType("application/json").content(createJson(patentId, "TYPE_B", null, null)))
                .andExpect(status().isForbidden());
        mvc.perform(put("/api/product-patent-associations/{id}", associationId).session(readOnly.session()).with(csrf())
                        .contentType("application/json").content("{\"rationale\":\"Denied\"}"))
                .andExpect(status().isForbidden());
        mvc.perform(post("/api/verify/product-patent-associations/{id}/decision", associationId)
                        .session(analyst.session()).with(csrf()).contentType("application/json")
                        .content("{\"decision\":\"CONFIRMED\"}"))
                .andExpect(status().isForbidden());
        mvc.perform(post("/api/products/{id}/patents", productId).session(analyst.session())
                        .contentType("application/json").content(createJson(patentId, "TYPE_C", null, null)))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/products/{id}/patents", productId)).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/product-patent-associations/{id}", associationId)).andExpect(status().isUnauthorized());
    }

    @Test
    void createRejectsServerManagedReviewAndCreatorProperties() throws Exception {
        User analyst = user("IP_ANALYST");
        long productId = createProduct(analyst, "Managed fields");
        long patentId = createPatent(analyst, "Managed fields");
        for (String body : List.of(
                "{\"patentId\":" + patentId + ",\"associationType\":\"TYPE\",\"reviewState\":\"CONFIRMED\"}",
                "{\"patentId\":" + patentId + ",\"associationType\":\"TYPE\",\"createdByUserId\":999}")) {
            mvc.perform(post("/api/products/{id}/patents", productId).session(analyst.session()).with(csrf())
                            .contentType("application/json").content(body))
                    .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("INVALID_REQUEST"));
        }
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM product_patent WHERE product_id=? AND patent_id=?",
                Integer.class, productId, patentId)).isZero();
    }

    @Test
    void auditFailureRollsBackAssociationCreationAndTriggerIsDropped() throws Exception {
        User analyst = user("IP_ANALYST");
        long productId = createProduct(analyst, "Audit failure");
        long patentId = createPatent(analyst, "Audit failure");
        String triggerName = "fail_association_audit_" + UUID.randomUUID().toString().replace("-", "");
        boolean triggerCreated = false;
        try {
            jdbc.execute("CREATE TRIGGER " + triggerName + " BEFORE INSERT ON audit_event FOR EACH ROW " +
                    "SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='forced association audit failure'");
            triggerCreated = true;
            mvc.perform(post("/api/products/{id}/patents", productId).session(analyst.session()).with(csrf())
                            .contentType("application/json").content(createJson(patentId, "ROLLBACK", null, null)))
                    .andExpect(status().is5xxServerError());
            assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM product_patent WHERE product_id=? AND patent_id=?",
                    Integer.class, productId, patentId)).isZero();
        } finally {
            if (triggerCreated) jdbc.execute("DROP TRIGGER " + triggerName);
        }
    }

    private User user(String roleKey) throws Exception {
        String suffix = UUID.randomUUID().toString();
        String email = "association-" + suffix + "@example.invalid";
        String password = "association-password-" + suffix;
        String displayName = "Association User " + suffix;
        jdbc.update("INSERT INTO app_user(email,password_hash,display_name,account_status) VALUES (?,?,?,'ACTIVE')",
                email, passwordEncoder.encode(password), displayName);
        long userId = jdbc.queryForObject("SELECT user_id FROM app_user WHERE email=?", Long.class, email);
        long roleId = jdbc.queryForObject("SELECT role_id FROM role WHERE role_key=?", Long.class, roleKey);
        jdbc.update("INSERT INTO user_role_assignment(user_id,role_id,scope_type,granted_by_user_id) VALUES (?,?,'GLOBAL',?)",
                userId, roleId, userId);
        MvcResult login = mvc.perform(post("/api/auth/login").with(csrf()).contentType("application/json")
                        .content("{\"email\":\"" + email + "\",\"password\":\"" + password + "\"}"))
                .andExpect(status().isOk()).andReturn();
        return new User(userId, displayName, (MockHttpSession) login.getRequest().getSession(false));
    }

    private long createProduct(User user, String label) throws Exception {
        String unique = label.replaceAll("[^A-Za-z0-9]", "") + UUID.randomUUID();
        MvcResult result = mvc.perform(post("/api/products").session(user.session()).with(csrf()).contentType("application/json")
                        .content("{\"productCode\":\"PC-" + unique + "\",\"name\":\"Product " + unique + "\"}"))
                .andExpect(status().isCreated()).andReturn();
        return id(result);
    }

    private long createPatent(User user, String label) throws Exception {
        String unique = label.replaceAll("[^A-Za-z0-9]", "") + UUID.randomUUID();
        MvcResult result = mvc.perform(post("/api/patents").session(user.session()).with(csrf()).contentType("application/json")
                        .content("{\"jurisdictionCode\":\"US\",\"recordKind\":\"APPLICATION\",\"identifierDisplay\":\"US-" + unique + "\",\"title\":\"Patent " + unique + "\"}"))
                .andExpect(status().isCreated()).andReturn();
        return id(result);
    }

    private long createSource(User user, String label) throws Exception {
        MvcResult result = mvc.perform(post("/api/source-references").session(user.session()).with(csrf())
                        .contentType("application/json").content("{\"sourceName\":\"Source " + label + " " +
                                UUID.randomUUID() + "\",\"sourceType\":\"PUBLICATION\"}"))
                .andExpect(status().isCreated()).andReturn();
        return id(result);
    }

    private long createAssociation(User user, long productId, long patentId, String type,
                                   String rationale, Long sourceId) throws Exception {
        MvcResult result = mvc.perform(post("/api/products/{id}/patents", productId).session(user.session()).with(csrf())
                        .contentType("application/json").content(createJson(patentId, type, rationale, sourceId)))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.reviewState").value("PENDING_REVIEW"))
                .andExpect(jsonPath("$.disclaimer").value(AssociationDisclaimer.TEXT)).andReturn();
        return id(result);
    }

    private String createJson(long patentId, String type, String rationale, Long sourceId) {
        StringBuilder json = new StringBuilder("{\"patentId\":").append(patentId)
                .append(",\"associationType\":\"").append(type).append('"');
        if (rationale != null) json.append(",\"rationale\":\"").append(rationale).append('"');
        if (sourceId != null) json.append(",\"sourceReferenceId\":").append(sourceId);
        return json.append('}').toString();
    }

    private org.springframework.test.web.servlet.ResultActions decide(User user, long associationId, String decision) throws Exception {
        return mvc.perform(post("/api/verify/product-patent-associations/{id}/decision", associationId)
                .session(user.session()).with(csrf()).contentType("application/json")
                .content("{\"decision\":\"" + decision + "\"}"));
    }

    private long id(MvcResult result) throws Exception {
        return Long.parseLong(com.jayway.jsonpath.JsonPath.read(result.getResponse().getContentAsString(), "$.id").toString());
    }

    private void assertAudit(long associationId, String action, long actorId,
                             boolean beforePresent, boolean afterPresent,
                             String expectedBeforeState, String expectedAfterState) {
        var rows = jdbc.query("SELECT actor_user_id,before_json,after_json FROM audit_event " +
                        "WHERE entity_type='PRODUCT_PATENT' AND entity_id=? AND action=? ORDER BY audit_event_id DESC LIMIT 1",
                (rs, row) -> new Object[]{rs.getLong(1), rs.getString(2), rs.getString(3)}, associationId, action);
        assertThat(rows).hasSize(1);
        assertThat(rows.getFirst()[0]).isEqualTo(actorId);
        assertThat(rows.getFirst()[1] != null).isEqualTo(beforePresent);
        assertThat(rows.getFirst()[2] != null).isEqualTo(afterPresent);
        if (expectedBeforeState != null) assertThat(rows.getFirst()[1].toString()).contains(expectedBeforeState);
        if (expectedAfterState != null) assertThat(rows.getFirst()[2].toString()).contains(expectedAfterState);
    }

    private void assertAuditText(long associationId, String action, String expectedBefore, String expectedAfter) {
        var rows = jdbc.query("SELECT before_json,after_json FROM audit_event WHERE entity_type='PRODUCT_PATENT' " +
                        "AND entity_id=? AND action=? ORDER BY audit_event_id DESC LIMIT 1",
                (rs, row) -> new String[]{rs.getString(1), rs.getString(2)}, associationId, action);
        assertThat(rows).hasSize(1);
        assertThat(rows.getFirst()[0]).contains(expectedBefore);
        assertThat(rows.getFirst()[1]).contains(expectedAfter);
    }

    private record User(long id, String displayName, MockHttpSession session) { }
}
