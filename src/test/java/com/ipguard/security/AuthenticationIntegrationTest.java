package com.ipguard.security;

import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@Testcontainers
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureMockMvc
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class AuthenticationIntegrationTest {
    static final String ADMIN="auth-admin@example.invalid", PASSWORD="auth-test-password";
    @Container static final MySQLContainer<?> MYSQL=new MySQLContainer<>("mysql:8.4")
            .withDatabaseName("ipguard_auth_test").withUsername("auth_test").withPassword("auth_test");
    @DynamicPropertySource static void properties(DynamicPropertyRegistry r) {
        r.add("spring.datasource.url",MYSQL::getJdbcUrl); r.add("spring.datasource.username",MYSQL::getUsername);
        r.add("spring.datasource.password",MYSQL::getPassword); r.add("BOOTSTRAP_ADMIN_EMAIL",()->ADMIN);
        r.add("BOOTSTRAP_ADMIN_DISPLAY_NAME",()->"Auth Admin"); r.add("BOOTSTRAP_ADMIN_PASSWORD",()->PASSWORD);
    }
    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;
    @Autowired PasswordEncoder encoder;
    @LocalServerPort int port;

    @Test @Order(1) void rawCookieCsrfTokenWorksForSpaAndWrongTokenIsForbidden() throws Exception {
        HttpClient client=HttpClient.newHttpClient();
        URI meUri=URI.create("http://localhost:"+port+"/api/auth/me");
        HttpResponse<String> initial=client.send(HttpRequest.newBuilder(meUri).GET().build(),HttpResponse.BodyHandlers.ofString());
        assertThat(initial.statusCode()).isEqualTo(401);
        String csrfSetCookie=initial.headers().allValues("Set-Cookie").stream()
                .filter(value -> value.startsWith("XSRF-TOKEN="))
                .findFirst().orElseThrow(() -> new AssertionError("GET response did not set XSRF-TOKEN; status="+
                        initial.statusCode()+", headers="+initial.headers().map()));
        String csrfValue=csrfSetCookie.substring("XSRF-TOKEN=".length()).split(";",2)[0];
        String body="{\"email\":\""+ADMIN+"\",\"password\":\""+PASSWORD+"\"}";
        URI loginUri=URI.create("http://localhost:"+port+"/api/auth/login");
        HttpRequest good=HttpRequest.newBuilder(loginUri).header("Content-Type","application/json")
                .header("Cookie","XSRF-TOKEN="+csrfValue).header("X-XSRF-TOKEN",csrfValue)
                .POST(HttpRequest.BodyPublishers.ofString(body)).build();
        assertThat(client.send(good,HttpResponse.BodyHandlers.ofString()).statusCode()).isEqualTo(200);

        HttpRequest bad=HttpRequest.newBuilder(loginUri).header("Content-Type","application/json")
                .header("Cookie","XSRF-TOKEN="+csrfValue).header("X-XSRF-TOKEN","incorrect-token")
                .POST(HttpRequest.BodyPublishers.ofString(body)).build();
        assertThat(client.send(bad,HttpResponse.BodyHandlers.ofString()).statusCode()).isEqualTo(403);
    }

    @Test @Order(2) void realHttpSessionEnforcesRequiredPasswordChangeOnProductApi() throws Exception {
        String email = "required-http-" + java.util.UUID.randomUUID() + "@example.invalid";
        String password = "RequiredHttpPassword#123";
        jdbc.update("INSERT INTO app_user(email,password_hash,display_name,account_status,must_change_password) VALUES (?,?,?,'ACTIVE',TRUE)",
                email, encoder.encode(password), "Required HTTP User");
        HttpClient client = HttpClient.newHttpClient();
        String base = "http://localhost:" + port;
        HttpResponse<String> initial = client.send(HttpRequest.newBuilder(URI.create(base + "/api/auth/me")).GET().build(), HttpResponse.BodyHandlers.ofString());
        assertThat(initial.statusCode()).isEqualTo(401);
        String csrfCookie = initial.headers().allValues("Set-Cookie").stream()
                .filter(value -> value.startsWith("XSRF-TOKEN="))
                .findFirst().orElseThrow(() -> new AssertionError("GET response did not set XSRF-TOKEN; status=" +
                        initial.statusCode() + ", headers=" + initial.headers().map()));
        String csrf = csrfCookie.substring("XSRF-TOKEN=".length()).split(";", 2)[0];
        String body = "{\"email\":\"" + email + "\",\"password\":\"" + password + "\"}";
        HttpResponse<String> login = client.send(HttpRequest.newBuilder(URI.create(base + "/api/auth/login"))
                .header("Content-Type", "application/json").header("Cookie", "XSRF-TOKEN=" + csrf)
                .header("X-XSRF-TOKEN", csrf).POST(HttpRequest.BodyPublishers.ofString(body)).build(), HttpResponse.BodyHandlers.ofString());
        assertThat(login.statusCode()).as(login.body()).isEqualTo(200);
        assertThat(login.body()).contains("\"mustChangePassword\":true");
        String sessionCookie = login.headers().allValues("Set-Cookie").stream().filter(v -> v.startsWith("JSESSIONID="))
                .findFirst().orElseThrow(() -> new AssertionError("Successful login did not issue JSESSIONID: " + login.headers().map())).split(";", 2)[0];
        HttpResponse<String> restricted = client.send(HttpRequest.newBuilder(URI.create(base + "/api/products"))
                .header("Cookie", sessionCookie).GET().build(), HttpResponse.BodyHandlers.ofString());
        assertThat(restricted.statusCode()).isEqualTo(403);
        assertThat(restricted.body()).contains("\"error\":\"PASSWORD_CHANGE_REQUIRED\"", "\"code\":\"PASSWORD_CHANGE_REQUIRED\"");
    }

    @Test void activeUserCanLoginAndMeReturnsRolesAndAudit() throws Exception {
        int loginSuccessesBefore=auditCount("LOGIN_SUCCESS");
        MvcResult result=mvc.perform(post("/api/auth/login").with(csrf()).contentType("application/json")
                .content("{\"email\":\""+ADMIN+"\",\"password\":\""+PASSWORD+"\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.roles[0]").value("ADMIN")).andReturn();
        assertThat(result.getResponse().getCookie("JSESSIONID")).isNotNull();
        assertThat(jdbc.queryForObject("SELECT last_login_at IS NOT NULL FROM app_user WHERE email=?",Boolean.class,ADMIN)).isTrue();
        assertThat(auditCount("LOGIN_SUCCESS")).isEqualTo(loginSuccessesBefore+1);
        mvc.perform(get("/api/auth/me").session((org.springframework.mock.web.MockHttpSession)result.getRequest().getSession(false)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.displayName").value("Auth Admin"));
    }

    @Test void wrongPasswordAndUnknownEmailShareGenericResponseAndFailureAudits() throws Exception {
        int failuresBefore=auditCount("LOGIN_FAILURE");
        int unknownAccountFailuresBefore=jdbc.queryForObject(
                "SELECT COUNT(*) FROM audit_event WHERE action='LOGIN_FAILURE' AND actor_user_id IS NULL",Integer.class);
        String wrong=mvc.perform(post("/api/auth/login").with(csrf()).contentType("application/json")
                .content("{\"email\":\""+ADMIN+"\",\"password\":\"wrong\"}"))
                .andExpect(status().isUnauthorized()).andReturn().getResponse().getContentAsString();
        String missing=mvc.perform(post("/api/auth/login").with(csrf()).contentType("application/json")
                .content("{\"email\":\"missing@example.invalid\",\"password\":\"wrong\"}"))
                .andExpect(status().isUnauthorized()).andReturn().getResponse().getContentAsString();
        assertThat(wrong).contains("Invalid email or password", "attemptsRemaining");
        assertThat(missing).contains("Invalid email or password").doesNotContain("attemptsRemaining");
        assertThat(auditCount("LOGIN_FAILURE")).isEqualTo(failuresBefore+2);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM audit_event WHERE action='LOGIN_FAILURE' AND actor_user_id IS NULL",Integer.class))
                .isEqualTo(unknownAccountFailuresBefore+1);
    }

    @Test void disabledAccountCannotLogin() throws Exception {
        String email="disabled-"+java.util.UUID.randomUUID()+"@example.invalid";
        jdbc.update("INSERT INTO app_user(email,password_hash,display_name,account_status) VALUES (?,?,?,'DISABLED')",
                email,encoder.encode("disabled-password"),"Disabled User");
        mvc.perform(post("/api/auth/login").with(csrf()).contentType("application/json")
                .content("{\"email\":\""+email+"\",\"password\":\"disabled-password\"}"))
                .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.error").value("Invalid email or password"));
    }

    @Test void meRequiresAuthenticationAndLogoutInvalidatesSession() throws Exception {
        mvc.perform(get("/api/auth/me")).andExpect(status().isUnauthorized());
        MvcResult login=mvc.perform(post("/api/auth/login").with(csrf()).contentType("application/json")
                .content("{\"email\":\""+ADMIN+"\",\"password\":\""+PASSWORD+"\"}"))
                .andExpect(status().isOk()).andReturn();
        var session=(org.springframework.mock.web.MockHttpSession)login.getRequest().getSession(false);
        mvc.perform(post("/api/auth/logout").session(session).with(csrf())).andExpect(status().isNoContent());
        mvc.perform(get("/api/auth/me").session(session)).andExpect(status().isUnauthorized());
    }

    @Test void permissionMatcherDeniesAuthenticatedUserWithoutAuthority() throws Exception {
        createAnalyst();
        MvcResult login=mvc.perform(post("/api/auth/login").with(csrf()).contentType("application/json")
                .content("{\"email\":\"analyst@example.invalid\",\"password\":\"analyst-password\"}"))
                .andExpect(status().isOk()).andReturn();
        mvc.perform(get("/api/admin/probe").session((org.springframework.mock.web.MockHttpSession)login.getRequest().getSession(false)))
                .andExpect(status().isForbidden());
    }
    private int auditCount(String action) { return jdbc.queryForObject("SELECT COUNT(*) FROM audit_event WHERE action=?",Integer.class,action); }
    private void createAnalyst() {
        jdbc.update("INSERT INTO app_user(email,password_hash,display_name,account_status) VALUES ('analyst@example.invalid',?,'Analyst','ACTIVE')",encoder.encode("analyst-password"));
        long uid=jdbc.queryForObject("SELECT user_id FROM app_user WHERE email='analyst@example.invalid'",Long.class);
        long rid=jdbc.queryForObject("SELECT role_id FROM role WHERE role_key='IP_ANALYST'",Long.class);
        jdbc.update("INSERT INTO user_role_assignment(user_id,role_id,scope_type,granted_by_user_id) VALUES (?,?,'GLOBAL',?)",uid,rid,uid);
    }
}
