package com.ipguard.security;

import com.ipguard.admin.PasswordPolicy;
import com.ipguard.product.service.AuditEventWriter;
import com.ipguard.product.service.GlobalPermissionAuthorizer;
import com.ipguard.product.service.ProductApiExceptions.BadRequest;
import com.ipguard.product.service.ProductApiExceptions.Conflict;
import com.ipguard.product.service.ProductApiExceptions.NotFound;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.time.Duration;
import java.util.List;
import java.util.Locale;
import java.util.Map;

@RestController
@RequestMapping("/api/auth")
public class AuthController {
    private final JdbcTemplate jdbc;
    private final PasswordEncoder passwordEncoder;
    private final DatabaseUserDetailsService users;
    private final PasswordPolicy passwordPolicy;
    private final AuditEventWriter audit;
    private final GlobalPermissionAuthorizer authorizer;
    private final int maxFailedLogins;

    public AuthController(JdbcTemplate jdbc, PasswordEncoder passwordEncoder, DatabaseUserDetailsService users,
                          PasswordPolicy passwordPolicy, AuditEventWriter audit, GlobalPermissionAuthorizer authorizer,
                          @org.springframework.beans.factory.annotation.Value("${ipguard.security.max-failed-logins:5}") int maxFailedLogins) {
        if (maxFailedLogins < 1) throw new IllegalArgumentException("ipguard.security.max-failed-logins must be at least 1.");
        this.jdbc = jdbc;
        this.passwordEncoder = passwordEncoder;
        this.users = users;
        this.passwordPolicy = passwordPolicy;
        this.audit = audit;
        this.authorizer = authorizer;
        this.maxFailedLogins = maxFailedLogins;
    }

    public record LoginRequest(String email, String password) { }
    public record RequiredPasswordChangeRequest(@NotBlank String newPassword) { }
    public record Me(long userId, String displayName, List<String> roles, boolean mustChangePassword,
                     List<String> permissions) { }
    private record Account(long id, String hash, String name, String status, int failedAttempts,
                           boolean mustChangePassword) { }
    private record PasswordAudit(boolean mustChangePassword) { }

    @PostMapping("/login")
    @Transactional
    public ResponseEntity<?> login(@RequestBody LoginRequest request, HttpServletRequest req, HttpServletResponse res) {
        String email = request == null || request.email() == null ? "" : request.email().trim().toLowerCase(Locale.ROOT);
        String raw = request == null || request.password() == null ? "" : request.password();
        var accounts = jdbc.query("SELECT user_id,password_hash,display_name,account_status,failed_login_attempts,must_change_password " +
                        "FROM app_user WHERE email=? FOR UPDATE",
                (r, n) -> new Account(r.getLong("user_id"), r.getString("password_hash"), r.getString("display_name"),
                        r.getString("account_status"), r.getInt("failed_login_attempts"), r.getBoolean("must_change_password")), email);
        Account account = accounts.isEmpty() ? null : accounts.getFirst();
        boolean passwordMatches = account != null && passwordEncoder.matches(raw, account.hash());

        if (account == null) {
            recordLoginFailure(account);
            return invalidCredentials();
        }
        if ("LOCKED".equals(account.status())) {
            recordLoginFailure(account);
            return passwordMatches
                    ? ResponseEntity.status(401).body(Map.of("error", "Your account has been locked due to repeated unsuccessful login attempts. Please contact your administrator.", "code", "ACCOUNT_LOCKED"))
                    : invalidCredentials();
        }
        if (!"ACTIVE".equals(account.status())) {
            recordLoginFailure(account);
            return invalidCredentials();
        }
        if (!passwordMatches) {
            int attempts = account.failedAttempts() + 1;
            jdbc.update("UPDATE app_user SET failed_login_attempts=?,account_status=?,locked_at=IF(?='LOCKED',UTC_TIMESTAMP(6),NULL) WHERE user_id=?",
                    Math.min(attempts, maxFailedLogins), attempts >= maxFailedLogins ? "LOCKED" : "ACTIVE",
                    attempts >= maxFailedLogins ? "LOCKED" : "ACTIVE", account.id());
            recordLoginFailure(account);
            if (attempts >= maxFailedLogins) {
                audit.writeSystem("app_user", account.id(), "ACCOUNT_LOCKED",
                        Map.of("accountStatus", "ACTIVE", "failedLoginAttempts", account.failedAttempts()),
                        Map.of("accountStatus", "LOCKED", "failedLoginAttempts", maxFailedLogins));
                return ResponseEntity.status(401).body(Map.of("error", "Your account has been locked due to repeated unsuccessful login attempts. Please contact your administrator.", "code", "ACCOUNT_LOCKED"));
            }
            int remaining = maxFailedLogins - attempts;
            String message = remaining == 1 ? "Invalid email or password. This is your last attempt."
                    : "Invalid email or password. You have " + remaining + " attempts remaining.";
            return ResponseEntity.status(401).body(Map.of("error", message, "code", "INVALID_CREDENTIALS", "attemptsRemaining", remaining));
        }

        long id = account.id();
        jdbc.update("UPDATE app_user SET last_login_at=UTC_TIMESTAMP(6),failed_login_attempts=0,locked_at=NULL WHERE user_id=?", id);
        jdbc.update("INSERT INTO audit_event(actor_user_id,entity_type,entity_id,action,occurred_at) VALUES (?, 'app_user', ?, 'LOGIN_SUCCESS', UTC_TIMESTAMP(6))", id, id);
        var principal = users.loadUserByUsername(email);
        Authentication auth = new UsernamePasswordAuthenticationToken(principal, null, principal.getAuthorities());
        SecurityContext context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(auth);
        SecurityContextHolder.setContext(context);
        req.getSession(true);
        req.getSession(false).setAttribute("IPGUARD_MUST_CHANGE_PASSWORD_AT_LOGIN", account.mustChangePassword());
        req.changeSessionId();
        new HttpSessionSecurityContextRepository().saveContext(context, req, res);
        res.addHeader(HttpHeaders.SET_COOKIE, ResponseCookie.from("JSESSIONID", req.getSession(false).getId())
                .path("/").httpOnly(true).secure(req.isSecure()).sameSite("Lax").build().toString());
        clearCookie(res, "XSRF-TOKEN", req.isSecure());
        return ResponseEntity.ok(new Me(id, account.name(), roleNames(id), account.mustChangePassword(),
                authorizer.globalPermissions(auth)));
    }

    private ResponseEntity<Map<String, String>> invalidCredentials() {
        return ResponseEntity.status(401).body(Map.of("error", "Invalid email or password", "code", "INVALID_CREDENTIALS"));
    }

    private void recordLoginFailure(Account account) {
        jdbc.update("INSERT INTO audit_event(actor_user_id,entity_type,entity_id,action,occurred_at,reason) " +
                        "VALUES (?, 'app_user', ?, 'LOGIN_FAILURE', UTC_TIMESTAMP(6), 'Invalid credentials')",
                account == null ? null : account.id(), account == null ? 0L : account.id());
    }

    @PostMapping("/complete-required-password-change")
    @Transactional
    public Me completeRequiredPasswordChange(@Valid @RequestBody RequiredPasswordChangeRequest request,
                                             Authentication authentication, HttpServletRequest req,
                                             HttpServletResponse res) {
        String email = authentication.getName();
        Account account = jdbc.query("SELECT user_id,password_hash,display_name,account_status,failed_login_attempts,must_change_password " +
                        "FROM app_user WHERE email=? FOR UPDATE",
                rs -> rs.next() ? new Account(rs.getLong("user_id"), rs.getString("password_hash"), rs.getString("display_name"),
                        rs.getString("account_status"), rs.getInt("failed_login_attempts"), rs.getBoolean("must_change_password")) : null,
                email);
        if (account == null) throw new NotFound("User", 0);
        if (!account.mustChangePassword()) throw new Conflict("No required password change is pending.", "PASSWORD_CHANGE_NOT_REQUIRED");
        passwordPolicy.validate(request.newPassword());
        if (passwordEncoder.matches(request.newPassword(), account.hash()))
            throw new BadRequest("The new password must differ from the current password.", "PASSWORD_REUSE");

        jdbc.update("UPDATE app_user SET password_hash=?,must_change_password=FALSE WHERE user_id=?",
                passwordEncoder.encode(request.newPassword()), account.id());
        audit.write(account.id(), "app_user", account.id(), "PASSWORD_CHANGED",
                new PasswordAudit(true), new PasswordAudit(false));
        req.changeSessionId();
        req.getSession(false).setAttribute("IPGUARD_MUST_CHANGE_PASSWORD_AT_LOGIN", false);
        var principal = users.loadUserByUsername(email);
        Authentication refreshed = new UsernamePasswordAuthenticationToken(principal, null, principal.getAuthorities());
        SecurityContextHolder.getContext().setAuthentication(refreshed);
        new HttpSessionSecurityContextRepository().saveContext(SecurityContextHolder.getContext(), req, res);
        res.addHeader(HttpHeaders.SET_COOKIE, ResponseCookie.from("JSESSIONID", req.getSession(false).getId())
                .path("/").httpOnly(true).secure(req.isSecure()).sameSite("Lax").build().toString());
        return new Me(account.id(), account.name(), roleNames(account.id()), false,
                authorizer.globalPermissions(refreshed));
    }

    @PostMapping("/logout")
    @Transactional
    public ResponseEntity<Void> logout(Authentication auth, HttpServletRequest req, HttpServletResponse res) {
        if (auth != null && auth.isAuthenticated()) {
            Long id = jdbc.queryForObject("SELECT user_id FROM app_user WHERE email=?", Long.class, auth.getName());
            jdbc.update("INSERT INTO audit_event(actor_user_id,entity_type,entity_id,action,occurred_at) VALUES (?, 'app_user', ?, 'LOGOUT', UTC_TIMESTAMP(6))", id, id);
        }
        var session = req.getSession(false);
        if (session != null) session.invalidate();
        SecurityContextHolder.clearContext();
        clearCookie(res, "JSESSIONID", req.isSecure());
        clearCookie(res, "XSRF-TOKEN", req.isSecure());
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/me")
    public ResponseEntity<?> me(Authentication auth, HttpServletRequest req) {
        Account account = jdbc.queryForObject("SELECT user_id,password_hash,display_name,account_status,failed_login_attempts,must_change_password " +
                        "FROM app_user WHERE email=?", (rs, row) -> new Account(rs.getLong("user_id"), rs.getString("password_hash"),
                        rs.getString("display_name"), rs.getString("account_status"), rs.getInt("failed_login_attempts"), rs.getBoolean("must_change_password")), auth.getName());
        if (!"ACTIVE".equals(account.status())) {
            var session = req.getSession(false);
            if (session != null) session.invalidate();
            SecurityContextHolder.clearContext();
            return ResponseEntity.status(401).body(Map.of("error", "Authentication is required.", "code", "UNAUTHORIZED"));
        }
        var session = req.getSession(false);
        if (account.mustChangePassword() && session != null
                && !Boolean.TRUE.equals(session.getAttribute("IPGUARD_MUST_CHANGE_PASSWORD_AT_LOGIN"))) {
            session.invalidate();
            SecurityContextHolder.clearContext();
            return ResponseEntity.status(401).body(Map.of("error", "Authentication is required.", "code", "UNAUTHORIZED"));
        }
        return ResponseEntity.ok(new Me(account.id(), account.name(), roleNames(account.id()), account.mustChangePassword(),
                authorizer.globalPermissions(auth)));
    }

    private List<String> roleNames(long id) {
        return jdbc.queryForList("SELECT DISTINCT r.role_key FROM user_role_assignment a JOIN role r ON r.role_id=a.role_id WHERE a.user_id=? AND a.scope_type='GLOBAL' AND (a.expires_at IS NULL OR a.expires_at>UTC_TIMESTAMP(6)) ORDER BY r.role_key", String.class, id);
    }

    private void clearCookie(HttpServletResponse response, String name, boolean secure) {
        response.addHeader(HttpHeaders.SET_COOKIE, ResponseCookie.from(name, "").path("/").httpOnly(name.equals("JSESSIONID"))
                .secure(secure).sameSite("Lax").maxAge(Duration.ZERO).build().toString());
    }
}
