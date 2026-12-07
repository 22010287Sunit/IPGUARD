package com.ipguard.product;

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

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@Testcontainers
@SpringBootTest
@AutoConfigureMockMvc
class ProductPortfolioIntegrationTest {
    private static final String ADMIN_EMAIL = "products-bootstrap@example.invalid";
    private static final String ADMIN_PASSWORD = "products-test-password";

    @Container
    static final MySQLContainer<?> MYSQL = new MySQLContainer<>("mysql:8.4")
            .withDatabaseName("ipguard_products_test").withUsername("products_test").withPassword("products_test");

    @DynamicPropertySource
    static void database(DynamicPropertyRegistry properties) {
        properties.add("spring.datasource.url", MYSQL::getJdbcUrl);
        properties.add("spring.datasource.username", MYSQL::getUsername);
        properties.add("spring.datasource.password", MYSQL::getPassword);
        properties.add("BOOTSTRAP_ADMIN_EMAIL", () -> ADMIN_EMAIL);
        properties.add("BOOTSTRAP_ADMIN_DISPLAY_NAME", () -> "Products Test Admin");
        properties.add("BOOTSTRAP_ADMIN_PASSWORD", () -> ADMIN_PASSWORD);
    }

    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;
    @Autowired PasswordEncoder passwordEncoder;

    @Test
    void productCreateSearchUpdateArchiveAndAudit() throws Exception {
        MockHttpSession session = adminSession();
        String suffix = UUID.randomUUID().toString();
        String code = "P-" + suffix;
        String name = "Medicine " + suffix;

        MvcResult created = mvc.perform(post("/api/products").session(session).with(csrf()).contentType("application/json")
                        .content(productJson(code, name)))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.status").value("ACTIVE")).andReturn();
        long productId = readId(created);
        long actorId = userId(ADMIN_EMAIL);
        assertAudit("product", productId, "PRODUCT_CREATED", actorId, false, true);

        mvc.perform(get("/api/products").session(session).param("search", suffix))
                .andExpect(status().isOk()).andExpect(jsonPath("$.content.length()").value(1))
                .andExpect(jsonPath("$.pageNumber").value(0)).andExpect(jsonPath("$.pageSize").value(20))
                .andExpect(jsonPath("$.totalElements").value(1)).andExpect(jsonPath("$.totalPages").value(1));

        mvc.perform(put("/api/products/{id}", productId).session(session).with(csrf()).contentType("application/json")
                        .content(productJson(code, "Updated " + name)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.name").value("Updated " + name));
        assertAudit("product", productId, "PRODUCT_UPDATED", actorId, true, true);

        mvc.perform(post("/api/products/{id}/archive", productId).session(session).with(csrf()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("ARCHIVED"));
        assertAudit("product", productId, "PRODUCT_ARCHIVED", actorId, true, true);
        mvc.perform(get("/api/products").session(session).param("search", suffix))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(0));
        mvc.perform(get("/api/products").session(session).param("search", suffix).param("includeArchived", "true"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.content[0].status").value("ARCHIVED"));
    }

    @Test
    void duplicateProductCodeReturnsConflictAndClearMessage() throws Exception {
        MockHttpSession session = adminSession();
        String code = "D-" + UUID.randomUUID();
        mvc.perform(post("/api/products").session(session).with(csrf()).contentType("application/json")
                .content(productJson(code, "First"))).andExpect(status().isCreated());
        mvc.perform(post("/api/products").session(session).with(csrf()).contentType("application/json")
                        .content(productJson(code, "Second")))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.detail").value("A product with product_code '" + code + "' already exists."));
    }

    @Test
    void portfoliosCanBeCreatedSearchedArchivedAndAssignedProductsWithAudit() throws Exception {
        MockHttpSession session = adminSession();
        String suffix = UUID.randomUUID().toString();
        long actorId = userId(ADMIN_EMAIL);
        MvcResult productResult = mvc.perform(post("/api/products").session(session).with(csrf()).contentType("application/json")
                .content(productJson("PT-" + suffix, "Product " + suffix))).andExpect(status().isCreated()).andReturn();
        long productId = readId(productResult);

        MvcResult portfolioResult = mvc.perform(post("/api/portfolios").session(session).with(csrf()).contentType("application/json")
                        .content("{\"name\":\"Portfolio " + suffix + "\",\"description\":\"test\"}"))
                .andExpect(status().isCreated()).andReturn();
        long portfolioId = readId(portfolioResult);
        assertAudit("portfolio", portfolioId, "PORTFOLIO_CREATED", actorId, false, true);

        mvc.perform(get("/api/portfolios/{id}", portfolioId).session(session))
                .andExpect(status().isOk()).andExpect(jsonPath("$.products.length()").value(0));
        mvc.perform(put("/api/portfolios/{id}/products/{productId}", portfolioId, productId).session(session).with(csrf()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.products[0].id").value(productId));
        assertAudit("portfolio_product", portfolioId, "PRODUCT_ASSIGNED_TO_PORTFOLIO", actorId, false, true);

        mvc.perform(delete("/api/portfolios/{id}/products/{productId}", portfolioId, productId).session(session).with(csrf()))
                .andExpect(status().isNoContent());
        assertAudit("portfolio_product", portfolioId, "PRODUCT_REMOVED_FROM_PORTFOLIO", actorId, true, false);
        mvc.perform(get("/api/portfolios").session(session).param("search", suffix))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(1));
        mvc.perform(post("/api/portfolios/{id}/archive", portfolioId).session(session).with(csrf()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("ARCHIVED"));
        assertAudit("portfolio", portfolioId, "PORTFOLIO_ARCHIVED", actorId, true, true);
        mvc.perform(get("/api/portfolios").session(session).param("search", suffix))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(0));
    }

    @Test
    void duplicatePortfolioNameReturnsConflict() throws Exception {
        MockHttpSession session = adminSession();
        String name = "Portfolio " + UUID.randomUUID();
        String json = "{\"name\":\"" + name + "\"}";
        mvc.perform(post("/api/portfolios").session(session).with(csrf()).contentType("application/json").content(json))
                .andExpect(status().isCreated());
        mvc.perform(post("/api/portfolios").session(session).with(csrf()).contentType("application/json").content(json))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("DUPLICATE_RESOURCE"));
    }

    @Test
    void readOnlyUserCannotWriteAndUnauthenticatedUserGets401() throws Exception {
        mvc.perform(post("/api/products").with(csrf()).contentType("application/json")
                        .content(productJson("unauth-" + UUID.randomUUID(), "Unauthorized")))
                .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("UNAUTHORIZED"));

        String email = "readonly-" + UUID.randomUUID() + "@example.invalid";
        String password = "read-only-password";
        jdbc.update("INSERT INTO app_user(email,password_hash,display_name,account_status) VALUES (?,?,?,'ACTIVE')",
                email, passwordEncoder.encode(password), "Read Only");
        long userId = userId(email);
        long roleId = jdbc.queryForObject("SELECT role_id FROM role WHERE role_key='EXEC_VIEWER'", Long.class);
        jdbc.update("INSERT INTO user_role_assignment(user_id,role_id,scope_type,granted_by_user_id) VALUES (?,?,'GLOBAL',?)",
                userId, roleId, userId);
        MockHttpSession session = login(email, password);
        mvc.perform(post("/api/products").session(session).with(csrf()).contentType("application/json")
                        .content(productJson("readonly-" + UUID.randomUUID(), "Forbidden")))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("FORBIDDEN"));
        mvc.perform(get("/api/products").session(session)).andExpect(status().isOk());
    }

    @Test
    void swaggerDocumentationRequiresLogin() throws Exception {
        mvc.perform(get("/v3/api-docs")).andExpect(status().isUnauthorized());
        mvc.perform(get("/v3/api-docs").session(adminSession())).andExpect(status().isOk())
                .andExpect(jsonPath("$.paths['/api/products']").exists());
    }

    private MockHttpSession adminSession() throws Exception { return login(ADMIN_EMAIL, ADMIN_PASSWORD); }

    private MockHttpSession login(String email, String password) throws Exception {
        MvcResult result = mvc.perform(post("/api/auth/login").with(csrf()).contentType("application/json")
                        .content("{\"email\":\"" + email + "\",\"password\":\"" + password + "\"}"))
                .andExpect(status().isOk()).andReturn();
        return (MockHttpSession) result.getRequest().getSession(false);
    }

    private long readId(MvcResult result) throws Exception {
        return Long.parseLong(com.jayway.jsonpath.JsonPath.read(result.getResponse().getContentAsString(), "$.id").toString());
    }

    private String productJson(String code, String name) {
        return "{\"productCode\":\"" + code + "\",\"name\":\"" + name + "\",\"ingredient\":\"ingredient\"}";
    }

    private long userId(String email) {
        return jdbc.queryForObject("SELECT user_id FROM app_user WHERE email=?", Long.class, email);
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
}
