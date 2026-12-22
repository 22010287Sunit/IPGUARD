package com.ipguard.security;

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
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.nullable;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.reset;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@Testcontainers
@SpringBootTest
@AutoConfigureMockMvc
class AuthorizationAndRoleAssignmentIntegrationTest {
    private static final String ADMIN_EMAIL = "authz-admin@example.invalid";
    private static final String ADMIN_PASSWORD = "authz-admin-password";

    @Container
    static final MySQLContainer<?> MYSQL = new MySQLContainer<>("mysql:8.4")
            .withDatabaseName("ipguard_authz_test").withUsername("authz_test").withPassword("authz_test");

    @DynamicPropertySource
    static void database(DynamicPropertyRegistry properties) {
        properties.add("spring.datasource.url", MYSQL::getJdbcUrl);
        properties.add("spring.datasource.username", MYSQL::getUsername);
        properties.add("spring.datasource.password", MYSQL::getPassword);
        properties.add("BOOTSTRAP_ADMIN_EMAIL", () -> ADMIN_EMAIL);
        properties.add("BOOTSTRAP_ADMIN_DISPLAY_NAME", () -> "Authorization Test Admin");
        properties.add("BOOTSTRAP_ADMIN_PASSWORD", () -> ADMIN_PASSWORD);
    }

    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;
    @Autowired PasswordEncoder encoder;
    @MockitoSpyBean AuditEventWriter auditWriter;

    @Test
    void globalAdministratorCanReadInstallationWideResources() throws Exception {
        long adminId = userId(ADMIN_EMAIL);
        long portfolio = portfolio("global-access");
        long product = product("global-access", null, adminId);
        long patent = patent("global-access", null, adminId);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM portfolio_product WHERE product_id=?", Integer.class, product)).isZero();
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM portfolio_patent WHERE patent_id=?", Integer.class, patent)).isZero();

        MockHttpSession session = adminSession();
        mvc.perform(get("/api/products/{id}", product).session(session))
                .andExpect(status().isOk()).andExpect(jsonPath("$.id").value(product));
        mvc.perform(get("/api/patents/{id}", patent).session(session))
                .andExpect(status().isOk()).andExpect(jsonPath("$.id").value(patent));
        mvc.perform(get("/api/portfolios/{id}", portfolio).session(session))
                .andExpect(status().isOk()).andExpect(jsonPath("$.id").value(portfolio));
    }

    @Test
    void portfolioGrantsUseUnionSemanticsAndDenyResourcesOutsideEveryGrantedPortfolio() throws Exception {
        long adminId = userId(ADMIN_EMAIL);
        long firstPortfolio = portfolio("union-first");
        long secondPortfolio = portfolio("union-second");
        long outsidePortfolio = portfolio("union-outside");
        long member = user("portfolio-member", null, null, null, null);
        assignment(member, "IP_ANALYST", firstPortfolio, "PORTFOLIO", null, adminId);
        assignment(member, "IP_ANALYST", secondPortfolio, "PORTFOLIO", null, adminId);
        long firstProduct = product("union-first", firstPortfolio, adminId);
        long secondProduct = product("union-second", secondPortfolio, adminId);
        long outsideProduct = product("union-outside", outsidePortfolio, adminId);

        MockHttpSession session = login(email(member), "password");
        mvc.perform(get("/api/products/{id}", firstProduct).session(session))
                .andExpect(status().isOk());
        mvc.perform(get("/api/products/{id}", secondProduct).session(session))
                .andExpect(status().isOk());
        mvc.perform(get("/api/products/{id}", outsideProduct).session(session))
                .andExpect(status().isForbidden());
    }

    @Test
    void portfolioUsersAreScopedOnDetailsMutationsAndPagedSearches() throws Exception {
        long adminId = userId(ADMIN_EMAIL);
        long portfolioA = portfolio("scope-a");
        long portfolioB = portfolio("scope-b");
        long member = user("scope-member", null, null, null, null);
        assignment(member, "IP_ANALYST", portfolioA, "PORTFOLIO", null, adminId);
        long productA = product("scope-a", portfolioA, adminId);
        long productB = product("scope-b", portfolioB, adminId);
        long patentA = patent("scope-a", portfolioA, adminId);
        long patentB = patent("scope-b", portfolioB, adminId);
        MockHttpSession session = login(email(member), "password");

        mvc.perform(get("/api/portfolios/{id}", portfolioB).session(session)).andExpect(status().isForbidden());
        mvc.perform(get("/api/products/{id}", productB).session(session)).andExpect(status().isForbidden());
        mvc.perform(put("/api/products/{id}", productB).session(session).with(csrf()).contentType("application/json")
                .content(productJson("blocked-" + UUID.randomUUID(), "Blocked"))).andExpect(status().isForbidden());
        mvc.perform(post("/api/products/{id}/archive", productB).session(session).with(csrf()))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/patents/{id}", patentB).session(session)).andExpect(status().isForbidden());
        mvc.perform(get("/api/portfolios?page=0&size=50").session(session))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].id").value(portfolioA));
        mvc.perform(get("/api/products?page=0&size=50").session(session))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].id").value(productA));
        mvc.perform(get("/api/patents?page=0&size=50").session(session))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].id").value(patentA));
    }

    @Test
    void orphanProductsAndPatentsAreVisibleOnlyToGlobalUsers() throws Exception {
        long adminId = userId(ADMIN_EMAIL);
        long portfolio = portfolio("orphan-scope");
        long member = user("orphan-member", null, null, null, null);
        assignment(member, "IP_ANALYST", portfolio, "PORTFOLIO", null, adminId);
        long orphanProduct = product("orphan-product", null, adminId);
        long orphanPatent = patent("orphan-patent", null, adminId);
        MockHttpSession session = login(email(member), "password");

        mvc.perform(get("/api/products/{id}", orphanProduct).session(session)).andExpect(status().isForbidden());
        mvc.perform(get("/api/patents/{id}", orphanPatent).session(session)).andExpect(status().isForbidden());
        mvc.perform(get("/api/products?page=0&size=50").session(session))
                .andExpect(status().isOk()).andExpect(jsonPath("$.content[?(@.id == " + orphanProduct + ")]").doesNotExist());
        mvc.perform(get("/api/patents?page=0&size=50").session(session))
                .andExpect(status().isOk()).andExpect(jsonPath("$.content[?(@.id == " + orphanPatent + ")]").doesNotExist());
        mvc.perform(get("/api/products/{id}", orphanProduct).session(adminSession())).andExpect(status().isOk());
        mvc.perform(get("/api/patents/{id}", orphanPatent).session(adminSession())).andExpect(status().isOk());
    }

    @Test
    void portfolioUsersCannotCreateGlobalResourcesAndSearchDoesNotRevealOtherPortfolios() throws Exception {
        long adminId = userId(ADMIN_EMAIL);
        long portfolioA = portfolio("search-a");
        long portfolioB = portfolio("search-b");
        long member = user("search-member", null, null, null, null);
        assignment(member, "IP_ANALYST", portfolioA, "PORTFOLIO", null, adminId);
        product("visible-search", portfolioA, adminId);
        product("secret-search", portfolioB, adminId);
        patent("visible-search", portfolioA, adminId);
        patent("secret-search", portfolioB, adminId);
        MockHttpSession session = login(email(member), "password");

        mvc.perform(post("/api/products").session(session).with(csrf()).contentType("application/json")
                .content(productJson("scoped-create-" + UUID.randomUUID(), "Scoped create")))
                .andExpect(status().isForbidden());
        String patentRequest = "{\"jurisdictionCode\":\"US\",\"recordKind\":\"GRANT\",\"identifierDisplay\":\"US-" + UUID.randomUUID() + "\"}";
        mvc.perform(post("/api/patents").session(session).with(csrf()).contentType("application/json")
                .content(patentRequest)).andExpect(status().isForbidden());

        mvc.perform(get("/api/products?search=secret-search").session(session))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(0));
        mvc.perform(get("/api/patents?search=secret-search").session(session))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(0));
        mvc.perform(get("/api/products?search=visible-search").session(session))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(1));
        mvc.perform(get("/api/patents?search=visible-search").session(session))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(1));
    }

    @Test
    void portfolioPaginationCountsAndNestedProductsContainOnlyAuthorizedRows() throws Exception {
        long adminId = userId(ADMIN_EMAIL);
        long portfolioA = portfolio("pages-a");
        long portfolioB = portfolio("pages-b");
        long member = user("pages-member", null, null, null, null);
        assignment(member, "IP_ANALYST", portfolioA, "PORTFOLIO", null, adminId);
        long[] productsA = {product("page-a1", portfolioA, adminId), product("page-a2", portfolioA, adminId), product("page-a3", portfolioA, adminId)};
        long productB = product("page-b", portfolioB, adminId);
        long[] patentsA = {patent("page-a1", portfolioA, adminId), patent("page-a2", portfolioA, adminId), patent("page-a3", portfolioA, adminId)};
        patent("page-b", portfolioB, adminId);
        MockHttpSession session = login(email(member), "password");

        mvc.perform(get("/api/products?page=0&size=2").session(session)).andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(3)).andExpect(jsonPath("$.totalPages").value(2))
                .andExpect(jsonPath("$.content.length()").value(2));
        mvc.perform(get("/api/products?page=1&size=2").session(session)).andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(3)).andExpect(jsonPath("$.content.length()").value(1));
        mvc.perform(get("/api/patents?page=0&size=2").session(session)).andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(3)).andExpect(jsonPath("$.totalPages").value(2));
        mvc.perform(get("/api/patents?page=1&size=2").session(session)).andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(3)).andExpect(jsonPath("$.content.length()").value(1));
        mvc.perform(get("/api/portfolios/{id}", portfolioA).session(session)).andExpect(status().isOk())
                .andExpect(jsonPath("$.products.length()").value(3))
                .andExpect(jsonPath("$.products[?(@.id == " + productB + ")]").doesNotExist());
        assertThat(productsA).hasSize(3);
        assertThat(patentsA).hasSize(3);
    }

    @Test
    void expiredAssignmentsDoNotAuthorizeAndDenialsAreAudited() throws Exception {
        long adminId = userId(ADMIN_EMAIL);
        long portfolio = portfolio("expired");
        long user = user("expired-member", null, null, null, null);
        long assignmentId = assignment(user, "IP_ANALYST", portfolio, "PORTFOLIO", null, adminId);
        jdbc.update("UPDATE user_role_assignment SET expires_at=DATE_SUB(UTC_TIMESTAMP(6), INTERVAL 1 HOUR) " +
                "WHERE assignment_id=?", assignmentId);
        long product = product("expired", portfolio, adminId);

        mvc.perform(get("/api/products/{id}", product).session(login(email(user), "password")))
                .andExpect(status().isForbidden());
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM audit_event WHERE action='AUTHORIZATION_DENIED' " +
                "AND actor_user_id=?", Integer.class, user)).isGreaterThanOrEqualTo(1);
    }

    @Test
    void grantsAndRevocationsTakeEffectInAnExistingSession() throws Exception {
        long adminId = userId(ADMIN_EMAIL);
        long portfolio = portfolio("same-session-revoke");
        long otherPortfolio = portfolio("same-session-revoke-other");
        long member = user("same-session-member", null, null, null, null);
        long assignment = assignment(member, "IP_ANALYST", portfolio, "PORTFOLIO", null, adminId);
        assignment(member, "IP_ANALYST", otherPortfolio, "PORTFOLIO", null, adminId);
        long product = product("same-session-revoke", portfolio, adminId);
        long otherProduct = product("same-session-revoke-other", otherPortfolio, adminId);
        MockHttpSession memberSession = login(email(member), "password");
        mvc.perform(get("/api/products/{id}", product).session(memberSession)).andExpect(status().isOk());
        mvc.perform(get("/api/products/{id}", otherProduct).session(memberSession)).andExpect(status().isOk());

        mvc.perform(delete("/api/admin/role-assignments/{id}", assignment).session(adminSession()).with(csrf()))
                .andExpect(status().isNoContent());
        mvc.perform(get("/api/products/{id}", product).session(memberSession)).andExpect(status().isForbidden());
        mvc.perform(get("/api/products/{id}", otherProduct).session(memberSession)).andExpect(status().isOk());
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM user_role_assignment WHERE user_id=? AND scope_type='PORTFOLIO' " +
                "AND portfolio_id=?", Integer.class, member, otherPortfolio)).isEqualTo(1);

        long readOnly = user("same-session-grant", "EXEC_VIEWER", "GLOBAL", null, null);
        MockHttpSession readOnlySession = login(email(readOnly), "password");
        mvc.perform(post("/api/products").session(readOnlySession).with(csrf()).contentType("application/json")
                        .content(productJson("same-session-grant", "Fresh Permission")))
                .andExpect(status().isForbidden());
        assignment(readOnly, "IP_ANALYST", null, "GLOBAL", null, adminId);
        mvc.perform(post("/api/products").session(readOnlySession).with(csrf()).contentType("application/json")
                        .content(productJson("same-session-grant", "Fresh Permission")))
                .andExpect(status().isCreated());
    }

    @Test
    void roleAssignmentEndpointDerivesPortfolioScopeAndAuditsTheAssignmentAndRevocation() throws Exception {
        long adminId = userId(ADMIN_EMAIL);
        long target = user("assignment-target", null, null, null, null);
        long portfolio = portfolio("assignment-api");
        Instant expiresAt = Instant.now().plusSeconds(3600).truncatedTo(java.time.temporal.ChronoUnit.MICROS);
        String body = "{\"roleKey\":\"IP_ANALYST\",\"portfolioId\":" + portfolio +
                ",\"expiresAt\":\"" + expiresAt + "\",\"scopeType\":\"GLOBAL\"}";
        MvcResult created = mvc.perform(post("/api/admin/users/{userId}/role-assignments", target)
                        .session(adminSession()).with(csrf()).contentType("application/json").content(body))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.scopeType").value("PORTFOLIO"))
                .andExpect(jsonPath("$.portfolioId").value(portfolio)).andReturn();
        long assignmentId = readLong(created, "$.assignmentId");
        assertThat(jdbc.queryForObject("SELECT scope_type FROM user_role_assignment WHERE assignment_id=?", String.class,
                assignmentId)).isEqualTo("PORTFOLIO");
        assertThat(jdbc.queryForObject("SELECT expires_at>UTC_TIMESTAMP(6) FROM user_role_assignment WHERE assignment_id=?",
                Boolean.class, assignmentId)).isTrue();
        assertAssignmentAudit("ROLE_ASSIGNMENT_CREATED", assignmentId, adminId, "after_json", target,
                "IP_ANALYST", portfolio, expiresAt);

        mvc.perform(delete("/api/admin/role-assignments/{id}", assignmentId).session(adminSession()).with(csrf()))
                .andExpect(status().isNoContent());
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM user_role_assignment WHERE assignment_id=?", Integer.class,
                assignmentId)).isZero();
        assertAssignmentAudit("ROLE_ASSIGNMENT_REVOKED", assignmentId, adminId, "before_json", target,
                "IP_ANALYST", portfolio, expiresAt);
        assertThat(jdbc.queryForObject("SELECT after_json IS NULL FROM audit_event WHERE action='ROLE_ASSIGNMENT_REVOKED' " +
                "AND entity_id=? ORDER BY audit_event_id DESC LIMIT 1", Boolean.class, assignmentId)).isTrue();
    }

    @Test
    void unauthorizedUsersCannotCreateOrRevokeAssignments() throws Exception {
        long adminId = userId(ADMIN_EMAIL);
        long portfolio = portfolio("unauthorized-assignment");
        long actor = user("unauthorized-actor", "IP_ANALYST", "PORTFOLIO", portfolio, null);
        long target = user("unauthorized-target", null, null, null, null);
        long assignment = assignment(target, "EXEC_VIEWER", portfolio, "PORTFOLIO", null, adminId);
        MockHttpSession session = login(email(actor), "password");
        mvc.perform(post("/api/admin/users/{userId}/role-assignments", target).session(session).with(csrf())
                        .contentType("application/json").content("{\"roleKey\":\"EXEC_VIEWER\",\"portfolioId\":" + portfolio + "}"))
                .andExpect(status().isForbidden());
        mvc.perform(delete("/api/admin/role-assignments/{id}", assignment).session(session).with(csrf()))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/admin/role-assignment-options").session(session))
                .andExpect(status().isForbidden());
        long manager = user("unauthorized-manager", "IP_MANAGER", "PORTFOLIO", portfolio, null);
        mvc.perform(post("/api/admin/users/{userId}/role-assignments", target)
                        .session(login(email(manager), "password")).with(csrf())
                        .contentType("application/json").content("{\"roleKey\":\"LEGAL_REVIEWER\",\"portfolioId\":" + portfolio + "}"))
                .andExpect(status().isForbidden());
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM audit_event WHERE actor_user_id=? " +
                "AND action='AUTHORIZATION_DENIED'", Integer.class, actor)).isGreaterThanOrEqualTo(2);
    }

    @Test
    void administratorsCanGrantPermittedRolesAndOptionsMatchTheScopePolicy() throws Exception {
        long portfolio = portfolio("permitted-roles");
        long target = user("permitted-target", null, null, null, null);
        for (String role : new String[]{"IP_MANAGER", "LEGAL_REVIEWER"}) {
            mvc.perform(post("/api/admin/users/{userId}/role-assignments", target).session(adminSession()).with(csrf())
                            .contentType("application/json").content("{\"roleKey\":\"" + role + "\",\"portfolioId\":" + portfolio + "}"))
                    .andExpect(status().isCreated()).andExpect(jsonPath("$.roleKey").value(role));
        }
        mvc.perform(post("/api/admin/users/{userId}/role-assignments", target).session(adminSession()).with(csrf())
                        .contentType("application/json").content("{\"roleKey\":\"EXEC_VIEWER\",\"scopeType\":\"GLOBAL\"}"))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.scopeType").value("GLOBAL"));
        mvc.perform(get("/api/admin/role-assignment-options").session(adminSession()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.grantableRolesByScope.GLOBAL").isArray())
                .andExpect(jsonPath("$.grantableRolesByScope.PORTFOLIO").isArray())
                .andExpect(jsonPath("$.grantableRolesByScope.MATTER").isArray());

        mvc.perform(post("/api/admin/users/{userId}/role-assignments", target).session(adminSession()).with(csrf())
                        .contentType("application/json").content("{\"roleKey\":\"ADMIN\",\"portfolioId\":" + portfolio + "}"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("ROLE_NOT_ASSIGNABLE"));
    }

    @Test
    void duplicateRoleAssignmentReturnsAConflict() throws Exception {
        long target = user("duplicate-assignment-target", null, null, null, null);
        String body = "{\"roleKey\":\"EXEC_VIEWER\",\"scopeType\":\"GLOBAL\"}";
        mvc.perform(post("/api/admin/users/{userId}/role-assignments", target).session(adminSession()).with(csrf())
                        .contentType("application/json").content(body))
                .andExpect(status().isCreated());
        mvc.perform(post("/api/admin/users/{userId}/role-assignments", target).session(adminSession()).with(csrf())
                        .contentType("application/json").content(body))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("DUPLICATE_ROLE_ASSIGNMENT"));
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM user_role_assignment WHERE user_id=? " +
                "AND role_id=(SELECT role_id FROM role WHERE role_key='EXEC_VIEWER') AND scope_type='GLOBAL'", Integer.class, target))
                .isEqualTo(1);
    }

    @Test
    void expiredRoleAssignmentDoesNotBlockAReplacementGrant() throws Exception {
        long target = user("expired-regrant-target", null, null, null, null);
        MvcResult firstGrant = mvc.perform(post("/api/admin/users/{userId}/role-assignments", target).session(adminSession()).with(csrf())
                        .contentType("application/json").content("{\"roleKey\":\"EXEC_VIEWER\",\"scopeType\":\"GLOBAL\"}"))
                .andExpect(status().isCreated()).andReturn();
        long expiredAssignmentId = readLong(firstGrant, "$.assignmentId");
        jdbc.update("UPDATE user_role_assignment SET expires_at=DATE_SUB(UTC_TIMESTAMP(6), INTERVAL 1 SECOND) " +
                "WHERE assignment_id=?", expiredAssignmentId);

        mvc.perform(post("/api/admin/users/{userId}/role-assignments", target).session(adminSession()).with(csrf())
                        .contentType("application/json").content("{\"roleKey\":\"EXEC_VIEWER\",\"scopeType\":\"GLOBAL\"}"))
                .andExpect(status().isCreated());
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM user_role_assignment WHERE user_id=? " +
                "AND role_id=(SELECT role_id FROM role WHERE role_key='EXEC_VIEWER') AND scope_type='GLOBAL'", Integer.class, target))
                .isEqualTo(2);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM user_role_assignment WHERE user_id=? " +
                "AND role_id=(SELECT role_id FROM role WHERE role_key='EXEC_VIEWER') AND scope_type='GLOBAL' " +
                "AND (expires_at IS NULL OR expires_at>UTC_TIMESTAMP(6))", Integer.class, target)).isEqualTo(1);
    }

    @Test
    void revokingOneLegacyDuplicateDoesNotAllowAnotherActiveDuplicate() throws Exception {
        long adminId = userId(ADMIN_EMAIL);
        long target = user("legacy-duplicate-target", null, null, null, null);
        long guardedAssignment = assignment(target, "EXEC_VIEWER", null, "GLOBAL", null, adminId);
        long remainingAssignment = assignment(target, "EXEC_VIEWER", null, "GLOBAL", null, adminId);

        mvc.perform(delete("/api/admin/role-assignments/{id}", guardedAssignment).session(adminSession()).with(csrf()))
                .andExpect(status().isNoContent());
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM user_role_assignment WHERE assignment_id=?", Integer.class,
                remainingAssignment)).isEqualTo(1);
        mvc.perform(post("/api/admin/users/{userId}/role-assignments", target).session(adminSession()).with(csrf())
                        .contentType("application/json").content("{\"roleKey\":\"EXEC_VIEWER\",\"scopeType\":\"GLOBAL\"}"))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("DUPLICATE_ROLE_ASSIGNMENT"));
    }

    @Test
    void concurrentDuplicateRoleAssignmentRequestsCreateOnlyOneAssignment() throws Exception {
        long target = user("concurrent-duplicate-target", null, null, null, null);
        String body = "{\"roleKey\":\"EXEC_VIEWER\",\"scopeType\":\"GLOBAL\"}";
        MockHttpSession firstSession = adminSession();
        MockHttpSession secondSession = adminSession();
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            Future<Integer> first = executor.submit(() -> {
                start.await();
                return mvc.perform(post("/api/admin/users/{userId}/role-assignments", target).session(firstSession).with(csrf())
                                .contentType("application/json").content(body))
                        .andReturn().getResponse().getStatus();
            });
            Future<Integer> second = executor.submit(() -> {
                start.await();
                return mvc.perform(post("/api/admin/users/{userId}/role-assignments", target).session(secondSession).with(csrf())
                                .contentType("application/json").content(body))
                        .andReturn().getResponse().getStatus();
            });
            start.countDown();
            assertThat(List.of(first.get(30, TimeUnit.SECONDS), second.get(30, TimeUnit.SECONDS)))
                    .containsExactlyInAnyOrder(201, 409);
        } finally {
            executor.shutdownNow();
        }
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM user_role_assignment WHERE user_id=? " +
                "AND role_id=(SELECT role_id FROM role WHERE role_key='EXEC_VIEWER') AND scope_type='GLOBAL'", Integer.class, target))
                .isEqualTo(1);
    }

    @Test
    void administratorsCannotGrantRolesToThemselves() throws Exception {
        long adminId = userId(ADMIN_EMAIL);
        mvc.perform(post("/api/admin/users/{userId}/role-assignments", adminId).session(adminSession()).with(csrf())
                        .contentType("application/json").content("{\"roleKey\":\"IP_MANAGER\",\"scopeType\":\"GLOBAL\"}"))
                .andExpect(status().isForbidden());
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM user_role_assignment WHERE user_id=? " +
                "AND role_id=(SELECT role_id FROM role WHERE role_key='IP_MANAGER')", Integer.class, adminId)).isZero();
    }

    @Test
    void auditFailureRollsBackAssignmentCreationAndRevocation() throws Exception {
        long adminId = userId(ADMIN_EMAIL);
        long portfolio = portfolio("audit-rollback");
        long target = user("audit-rollback-target", null, null, null, null);
        MockHttpSession admin = adminSession();

        failAuditFor("ROLE_ASSIGNMENT_CREATED");
        mvc.perform(post("/api/admin/users/{userId}/role-assignments", target).session(admin).with(csrf())
                        .contentType("application/json").content("{\"roleKey\":\"IP_ANALYST\",\"portfolioId\":" + portfolio + "}"))
                .andExpect(status().isInternalServerError());
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM user_role_assignment WHERE user_id=? AND role_id=" +
                "(SELECT role_id FROM role WHERE role_key='IP_ANALYST')", Integer.class, target)).isZero();

        reset(auditWriter);
        long assignment = assignment(target, "EXEC_VIEWER", portfolio, "PORTFOLIO", null, adminId);
        failAuditFor("ROLE_ASSIGNMENT_REVOKED");
        mvc.perform(delete("/api/admin/role-assignments/{id}", assignment).session(admin).with(csrf()))
                .andExpect(status().isInternalServerError());
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM user_role_assignment WHERE assignment_id=?", Integer.class,
                assignment)).isEqualTo(1);
    }

    @Test
    void familyMembershipCanBelongToMultipleFamiliesAndReviewsOnlyPendingMemberships() throws Exception {
        long adminId = userId(ADMIN_EMAIL);
        long portfolio = portfolio("family-review");
        long submitter = user("family-submitter", null, null, null, null);
        long reviewer = user("family-reviewer", null, null, null, null);
        assignment(submitter, "IP_ANALYST", portfolio, "PORTFOLIO", null, adminId);
        assignment(reviewer, "IP_MANAGER", portfolio, "PORTFOLIO", null, adminId);
        long patent = patent("family-review", portfolio, adminId);

        MvcResult firstFamily = mvc.perform(post("/api/patent-families").session(adminSession()).with(csrf())
                        .contentType("application/json").content("{\"name\":\"Family A " + UUID.randomUUID() + "\"}"))
                .andExpect(status().isCreated()).andReturn();
        long familyId = readLong(firstFamily, "$.familyId");
        MvcResult member = mvc.perform(post("/api/patent-families/{familyId}/members", familyId)
                        .session(login(email(submitter), "password")).with(csrf()).contentType("application/json")
                        .content("{\"patentId\":" + patent + ",\"membershipBasis\":\"SAME_PRIORITY\"}"))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.reviewState").value("PENDING_REVIEW")).andReturn();

        mvc.perform(post("/api/patent-families/{familyId}/members/{patentId}/decision", familyId, patent)
                        .session(login(email(reviewer), "password")).with(csrf()).contentType("application/json")
                        .content("{\"decision\":\"CONFIRMED\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.reviewState").value("CONFIRMED"))
                .andExpect(jsonPath("$.reviewedByUserId").value(reviewer));
        mvc.perform(post("/api/patent-families/{familyId}/members/{patentId}/decision", familyId, patent)
                        .session(login(email(reviewer), "password")).with(csrf()).contentType("application/json")
                        .content("{\"decision\":\"REJECTED\"}"))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("INVALID_REVIEW_TRANSITION"));

        String auditAfter = jdbc.queryForObject("SELECT after_json FROM audit_event WHERE action='PATENT_FAMILY_MEMBER_REVIEWED' " +
                "AND entity_id=? ORDER BY audit_event_id DESC LIMIT 1", String.class, familyId);
        String compactAudit = auditAfter.replaceAll("\\s+", "");
        assertThat(compactAudit).contains("\"reviewState\":\"CONFIRMED\"", "\"reviewedByUserId\":" + reviewer);
        assertThat(jdbc.queryForObject("SELECT actor_user_id FROM audit_event WHERE action='PATENT_FAMILY_MEMBER_REVIEWED' " +
                "AND entity_id=? ORDER BY audit_event_id DESC LIMIT 1", Long.class, familyId)).isEqualTo(reviewer);
        assertThat(jdbc.queryForObject("SELECT review_state FROM patent_family_member WHERE family_id=? AND patent_id=?",
                String.class, familyId, patent)).isEqualTo("CONFIRMED");

        MvcResult secondFamily = mvc.perform(post("/api/patent-families").session(adminSession()).with(csrf())
                        .contentType("application/json").content("{\"name\":\"Family B " + UUID.randomUUID() + "\"}"))
                .andExpect(status().isCreated()).andReturn();
        long secondId = readLong(secondFamily, "$.familyId");
        mvc.perform(post("/api/patent-families/{familyId}/members", secondId)
                        .session(login(email(submitter), "password")).with(csrf()).contentType("application/json")
                        .content("{\"patentId\":" + patent + ",\"membershipBasis\":\"SAME_PRIORITY\"}"))
                .andExpect(status().isCreated());
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM patent_family_member WHERE patent_id=?", Integer.class, patent))
                .isEqualTo(2);
    }

    @Test
    void portfolioPatentAssignmentIsAuditedAndReturnedOnlyForAuthorizedPortfolio() throws Exception {
        long adminId = userId(ADMIN_EMAIL);
        long portfolioA = portfolio("patent-assignment-a");
        long portfolioB = portfolio("patent-assignment-b");
        long memberA = user("patent-assignment-a-user", null, null, null, null);
        assignment(memberA, "IP_ANALYST", portfolioA, "PORTFOLIO", null, adminId);
        long patent = patent("portfolio-assignment", portfolioB, adminId);

        mvc.perform(put("/api/portfolios/{id}/patents/{patentId}", portfolioA, patent)
                        .session(login(email(memberA), "password")).with(csrf()))
                .andExpect(status().isForbidden());

        mvc.perform(put("/api/portfolios/{id}/patents/{patentId}", portfolioA, patent)
                        .session(adminSession()).with(csrf()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.patents[?(@.id == " + patent + ")]").exists());
        String after = jdbc.queryForObject("SELECT after_json FROM audit_event WHERE action='PATENT_ASSIGNED_TO_PORTFOLIO' " +
                "AND entity_id=? ORDER BY audit_event_id DESC LIMIT 1", String.class, portfolioA);
        assertThat(after.replaceAll("\\s+", "")).contains("\"portfolioId\":" + portfolioA,
                "\"patentId\":" + patent);

        mvc.perform(get("/api/portfolios/{id}", portfolioA).session(login(email(memberA), "password")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.patents[?(@.id == " + patent + ")]").exists());
        mvc.perform(delete("/api/portfolios/{id}/patents/{patentId}", portfolioA, patent)
                        .session(adminSession()).with(csrf())).andExpect(status().isNoContent());
        String before = jdbc.queryForObject("SELECT before_json FROM audit_event WHERE action='PATENT_REMOVED_FROM_PORTFOLIO' " +
                "AND entity_id=? ORDER BY audit_event_id DESC LIMIT 1", String.class, portfolioA);
        assertThat(before.replaceAll("\\s+", "")).contains("\"portfolioId\":" + portfolioA,
                "\"patentId\":" + patent);
        mvc.perform(get("/api/portfolios/{id}", portfolioA).session(login(email(memberA), "password")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.patents.length()").value(0));
    }

    @Test
    void familyReadsAndMembershipUpdatesAreScopedToAccessibleMemberPatents() throws Exception {
        long adminId = userId(ADMIN_EMAIL);
        long portfolioA = portfolio("family-api-a");
        long portfolioB = portfolio("family-api-b");
        long submitter = user("family-api-submitter", null, null, null, null);
        assignment(submitter, "IP_ANALYST", portfolioA, "PORTFOLIO", null, adminId);
        long patentA = patent("family-api-a", portfolioA, adminId);
        long patentB = patent("family-api-b", portfolioB, adminId);
        MvcResult created = mvc.perform(post("/api/patent-families").session(adminSession()).with(csrf())
                        .contentType("application/json").content("{\"name\":\"Family API " + UUID.randomUUID() + "\"}"))
                .andExpect(status().isCreated()).andReturn();
        long familyId = readLong(created, "$.familyId");
        MockHttpSession scoped = login(email(submitter), "password");
        mvc.perform(post("/api/patent-families/{familyId}/members", familyId).session(scoped).with(csrf())
                        .contentType("application/json").content("{\"patentId\":" + patentA +
                                ",\"membershipBasis\":\"SAME_PRIORITY\"}"))
                .andExpect(status().isCreated());

        mvc.perform(get("/api/patent-families").session(scoped)).andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.familyId == " + familyId + ")]").exists());
        mvc.perform(get("/api/patent-families/{familyId}", familyId).session(scoped))
                .andExpect(status().isOk());
        mvc.perform(get("/api/patent-families/{familyId}/members", familyId).session(scoped))
                .andExpect(status().isOk()).andExpect(jsonPath("$[0].patentId").value(patentA));
        mvc.perform(put("/api/patent-families/{familyId}/members/{patentId}", familyId, patentA)
                        .session(scoped).with(csrf()).contentType("application/json")
                        .content("{\"membershipBasis\":\"SAME_INVENTOR\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.membershipBasis").value("SAME_INVENTOR"));
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM audit_event WHERE action='PATENT_FAMILY_MEMBER_UPDATED' " +
                "AND actor_user_id=?", Integer.class, submitter)).isEqualTo(1);

        long otherUser = user("family-api-outsider", null, null, null, null);
        assignment(otherUser, "IP_ANALYST", portfolioB, "PORTFOLIO", null, adminId);
        MockHttpSession outsider = login(email(otherUser), "password");
        mvc.perform(get("/api/patent-families/{familyId}", familyId).session(outsider))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/patent-families/{familyId}/members", familyId).session(outsider))
                .andExpect(status().isForbidden());
        mvc.perform(put("/api/patent-families/{familyId}/members/{patentId}", familyId, patentB)
                        .session(outsider).with(csrf()).contentType("application/json")
                        .content("{\"membershipBasis\":\"SAME_PRIORITY\"}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void patentRelationshipTypesDirectionsValidationAndTransitionsAreAudited() throws Exception {
        long adminId=userId(ADMIN_EMAIL), portfolio=portfolio("relationships");
        long submitter=user("relationship-submitter",null,null,null,null);
        long reviewer=user("relationship-reviewer",null,null,null,null);
        assignment(submitter,"IP_ANALYST",portfolio,"PORTFOLIO",null,adminId);
        assignment(reviewer,"IP_MANAGER",portfolio,"PORTFOLIO",null,adminId);
        long from=patent("relationship-from",portfolio,adminId), to=patent("relationship-to",portfolio,adminId);
        MockHttpSession submitterSession=login(email(submitter),"password"), reviewerSession=login(email(reviewer),"password");
        String[] types={"PRIORITY","PCT_PARENT","NATIONAL_PHASE_FROM","CONTINUATION_OF","DIVISIONAL_FROM"};
        long firstId=-1;
        for(String type:types){
            MvcResult created=mvc.perform(post("/api/patent-relationships").session(submitterSession).with(csrf())
                    .contentType("application/json").content(relationshipJson(from,to,type)))
                    .andExpect(status().isCreated()).andExpect(jsonPath("$.fromPatentId").value(from))
                    .andExpect(jsonPath("$.toPatentId").value(to)).andExpect(jsonPath("$.reviewState").value("PENDING_REVIEW")).andReturn();
            long id=readLong(created,"$.id"); if(firstId<0) firstId=id;
        }
        mvc.perform(get("/api/patent-relationships?patentId={id}&direction=SOURCE",from).session(submitterSession))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(5));
        mvc.perform(get("/api/patent-relationships?patentId={id}&direction=TARGET",to).session(submitterSession))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(5));
        mvc.perform(get("/api/patent-relationships?patentId={id}&direction=EITHER",from).session(submitterSession))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(5));
        mvc.perform(put("/api/patent-relationships/{id}",firstId).session(submitterSession).with(csrf())
                .contentType("application/json").content("{\"effectiveDate\":\"2026-01-15\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.effectiveDate").value("2026-01-15"));
        mvc.perform(post("/api/patent-relationships").session(submitterSession).with(csrf()).contentType("application/json")
                .content(relationshipJson(from,to,"PRIORITY"))).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("DUPLICATE_PATENT_RELATIONSHIP"));
        mvc.perform(post("/api/patent-relationships").session(submitterSession).with(csrf()).contentType("application/json")
                .content(relationshipJson(from,from,"PRIORITY"))).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("SELF_RELATIONSHIP"));
        mvc.perform(post("/api/patent-relationships").session(submitterSession).with(csrf()).contentType("application/json")
                .content(relationshipJson(from,to,"DIVISION"))).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("INVALID_RELATIONSHIP_TYPE"));
        mvc.perform(post("/api/patent-relationships").session(adminSession()).with(csrf()).contentType("application/json")
                .content(relationshipJson(from,Long.MAX_VALUE,"PRIORITY"))).andExpect(status().isNotFound());
        mvc.perform(post("/api/patent-relationships").session(adminSession()).with(csrf()).contentType("application/json")
                .content("{\"fromPatentId\":"+from+",\"toPatentId\":"+to+",\"relationshipType\":\"PRIORITY\",\"sourceReferenceId\":999999999}"))
                .andExpect(status().isNotFound());

        mvc.perform(post("/api/patent-relationships/{id}/decision",firstId).session(reviewerSession).with(csrf())
                .contentType("application/json").content("{\"decision\":\"REJECTED\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.reviewState").value("REJECTED"));
        mvc.perform(post("/api/patent-relationships/{id}/resubmit",firstId).session(submitterSession).with(csrf()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.id").value(firstId))
                .andExpect(jsonPath("$.reviewState").value("PENDING_REVIEW"));
        mvc.perform(post("/api/patent-relationships/{id}/decision",firstId).session(reviewerSession).with(csrf())
                .contentType("application/json").content("{\"decision\":\"CONFIRMED\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.reviewState").value("CONFIRMED"));
        mvc.perform(post("/api/patent-relationships/{id}/resubmit",firstId).session(submitterSession).with(csrf()))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("INVALID_RELATIONSHIP_TRANSITION"));
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM audit_event WHERE entity_type='PATENT_RELATIONSHIP' AND entity_id=? " +
                "AND action IN ('PATENT_RELATIONSHIP_CREATED','PATENT_RELATIONSHIP_REVIEWED','PATENT_RELATIONSHIP_RESUBMITTED')",Integer.class,firstId)).isEqualTo(4);
        String snapshot=jdbc.queryForObject("SELECT after_json FROM audit_event WHERE entity_type='PATENT_RELATIONSHIP' AND entity_id=? " +
                "AND action='PATENT_RELATIONSHIP_RESUBMITTED' ORDER BY audit_event_id DESC LIMIT 1",String.class,firstId);
        assertThat(snapshot.replaceAll("\\s+","")).contains("\"relationshipId\":"+firstId,"\"fromPatentId\":"+from,
                "\"toPatentId\":"+to,"\"relationshipType\":\"PRIORITY\"","\"reviewState\":\"PENDING_REVIEW\"","\"actorUserId\":"+submitter);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM audit_event WHERE entity_type='PATENT_RELATIONSHIP' " +
                "AND entity_id=? AND action='PATENT_RELATIONSHIP_UPDATED' AND actor_user_id=?",Integer.class,firstId,submitter)).isEqualTo(1);
    }

    @Test
    void relationshipGetAndPagedListHideRowsWithEitherPatentOutsideScope() throws Exception {
        long adminId=userId(ADMIN_EMAIL), portfolioA=portfolio("relationship-scope-a"),
                portfolioB=portfolio("relationship-scope-b"), portfolioC=portfolio("relationship-scope-c");
        long user=user("relationship-scope-user",null,null,null,null);
        assignment(user,"IP_ANALYST",portfolioA,"PORTFOLIO",null,adminId);
        assignment(user,"IP_ANALYST",portfolioB,"PORTFOLIO",null,adminId);
        long from=patent("relationship-scope-from",portfolioA,adminId);
        long to=patent("relationship-scope-to",portfolioB,adminId);
        long outside=patent("relationship-scope-outside",portfolioC,adminId);
        MvcResult visible=mvc.perform(post("/api/patent-relationships").session(adminSession()).with(csrf())
                .contentType("application/json").content(relationshipJson(from,to,"PRIORITY"))).andExpect(status().isCreated()).andReturn();
        MvcResult hidden=mvc.perform(post("/api/patent-relationships").session(adminSession()).with(csrf())
                .contentType("application/json").content(relationshipJson(from,outside,"PCT_PARENT"))).andExpect(status().isCreated()).andReturn();
        long hiddenId=readLong(hidden,"$.id");
        MockHttpSession session=login(email(user),"password");
        mvc.perform(get("/api/patent-relationships/{id}",hiddenId).session(session)).andExpect(status().isForbidden());
        mvc.perform(get("/api/patent-relationships?patentId={id}&direction=SOURCE&page=0&size=1",from).session(session))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content.length()").value(1))
                .andExpect(jsonPath("$.content[0].id").value(readLong(visible,"$.id")));
        mvc.perform(get("/api/patent-relationships?patentId={id}&direction=SOURCE&page=1&size=1",from).session(session))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content.length()").value(0));
    }

    private String relationshipJson(long from,long to,String type){
        return "{\"fromPatentId\":"+from+",\"toPatentId\":"+to+",\"relationshipType\":\""+type+"\"}";
    }

    private void assertAssignmentAudit(String action, long assignmentId, long actorId, String jsonColumn,
                                       long targetId, String role, long portfolioId, Instant expiresAt) {
        var row = jdbc.query("SELECT actor_user_id," + jsonColumn + " FROM audit_event WHERE action=? AND entity_id=? " +
                        "ORDER BY audit_event_id DESC LIMIT 1",
                rs -> rs.next() ? new Object[]{rs.getLong(1), rs.getString(2)} : null, action, assignmentId);
        assertThat(row).isNotNull();
        assertThat(row[0]).isEqualTo(actorId);
        String compactJson = row[1].toString().replaceAll("\\s+", "");
        assertThat(compactJson).contains("\"targetUserId\":" + targetId, "\"roleKey\":\"" + role + "\"",
                "\"scopeType\":\"PORTFOLIO\"", "\"portfolioId\":" + portfolioId,
                "\"actorUserId\":" + actorId, "\"expiresAt\":\"" + expiresAt + "\"");
    }

    private void failAuditFor(String action) {
        doAnswer(invocation -> {
            if (action.equals(invocation.getArgument(3))) {
                throw new DataAccessResourceFailureException("forced audit failure");
            }
            return invocation.callRealMethod();
        }).when(auditWriter).write(anyLong(), anyString(), anyLong(), anyString(),
                nullable(Object.class), nullable(Object.class));
    }

    private long portfolio(String suffix) {
        String name = "Portfolio " + suffix + " " + UUID.randomUUID();
        jdbc.update("INSERT INTO portfolio(name,status,created_by_user_id) VALUES (?,'ACTIVE',?)",
                name, userId(ADMIN_EMAIL));
        return jdbc.queryForObject("SELECT portfolio_id FROM portfolio WHERE name=?", Long.class, name);
    }

    private long product(String suffix, Long portfolioId, long createdBy) {
        String code = "P-" + suffix + "-" + UUID.randomUUID();
        jdbc.update("INSERT INTO product(product_code,name,status,created_by_user_id) VALUES (?,?,'ACTIVE',?)",
                code, "Product " + suffix, createdBy);
        long productId = jdbc.queryForObject("SELECT product_id FROM product WHERE product_code=?", Long.class, code);
        if (portfolioId != null) jdbc.update("INSERT INTO portfolio_product(portfolio_id,product_id,added_by_user_id) VALUES (?,?,?)",
                portfolioId, productId, createdBy);
        return productId;
    }

    private long patent(String suffix, Long portfolioId, long createdBy) {
        long jurisdictionId = jdbc.queryForObject("SELECT jurisdiction_id FROM jurisdiction WHERE code='US'", Long.class);
        String identifier = "FAMILY-" + suffix + "-" + UUID.randomUUID();
        jdbc.update("INSERT INTO patent_record(jurisdiction_id,record_kind,normalized_identifier,identifier_display,title,created_by_user_id) " +
                        "VALUES (?,'GRANT',?,?,?,?)", jurisdictionId, identifier, identifier, "Patent " + suffix, createdBy);
        long patentId = jdbc.queryForObject("SELECT patent_id FROM patent_record WHERE jurisdiction_id=? AND normalized_identifier=? AND record_kind='GRANT'",
                Long.class, jurisdictionId, identifier);
        if (portfolioId != null) jdbc.update("INSERT INTO portfolio_patent(portfolio_id,patent_id,added_by_user_id) VALUES (?,?,?)",
                portfolioId, patentId, createdBy);
        return patentId;
    }

    private long user(String suffix, String roleKey, String scope, Long portfolioId, Instant expiresAt) {
        String email = suffix + "-" + UUID.randomUUID() + "@example.invalid";
        jdbc.update("INSERT INTO app_user(email,password_hash,display_name,account_status) VALUES (?,?,?,'ACTIVE')",
                email, encoder.encode("password"), suffix);
        long id = jdbc.queryForObject("SELECT user_id FROM app_user WHERE email=?", Long.class, email);
        if (roleKey != null) assignment(id, roleKey, portfolioId, scope, expiresAt, userId(ADMIN_EMAIL));
        return id;
    }

    private long assignment(long userId, String roleKey, Long portfolioId, String scope,
                            Instant expiresAt, long grantedBy) {
        long roleId = jdbc.queryForObject("SELECT role_id FROM role WHERE role_key=?", Long.class, roleKey);
        jdbc.update("INSERT INTO user_role_assignment(user_id,role_id,portfolio_id,scope_type,expires_at,granted_by_user_id) " +
                        "VALUES (?,?,?,?,?,?)", userId, roleId, portfolioId, scope,
                expiresAt == null ? null : Timestamp.from(expiresAt), grantedBy);
        return jdbc.queryForObject("SELECT assignment_id FROM user_role_assignment WHERE user_id=? AND role_id=? " +
                "AND scope_type=? AND portfolio_id <=> ? ORDER BY assignment_id DESC LIMIT 1", Long.class,
                userId, roleId, scope, portfolioId);
    }

    private MockHttpSession adminSession() throws Exception { return login(ADMIN_EMAIL, ADMIN_PASSWORD); }

    private MockHttpSession login(String email, String password) throws Exception {
        MvcResult result = mvc.perform(post("/api/auth/login").with(csrf()).contentType("application/json")
                        .content("{\"email\":\"" + email + "\",\"password\":\"" + password + "\"}"))
                .andExpect(status().isOk()).andReturn();
        return (MockHttpSession) result.getRequest().getSession(false);
    }

    private String email(long id) {
        return jdbc.queryForObject("SELECT email FROM app_user WHERE user_id=?", String.class, id);
    }

    private long userId(String email) {
        return jdbc.queryForObject("SELECT user_id FROM app_user WHERE email=?", Long.class, email);
    }

    private long readLong(MvcResult result, String jsonPath) throws Exception {
        return Long.parseLong(com.jayway.jsonpath.JsonPath.read(result.getResponse().getContentAsString(), jsonPath).toString());
    }

    private String productJson(String code, String name) {
        return "{\"productCode\":\"" + code + "\",\"name\":\"" + name + "\"}";
    }
}
