package com.ipguard.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
/** Enforces current account status and mandatory password replacement for existing sessions. */
public class AccountAccessFilter extends OncePerRequestFilter {
    static final String ACCOUNT_STATE_ATTRIBUTE = AccountAccessFilter.class.getName() + ".accountState";
    private final JdbcTemplate jdbc;

    public AccountAccessFilter(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    record AccountState(String status, boolean mustChangePassword) { }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated() || authentication instanceof AnonymousAuthenticationToken
                || !apiPath(request).startsWith("/api/")) {
            chain.doFilter(request, response);
            return;
        }

        var states = jdbc.query("SELECT account_status,must_change_password FROM app_user WHERE email=?",
                (rs, row) -> new AccountState(rs.getString("account_status"), rs.getBoolean("must_change_password")),
                authentication.getName());
        if (!states.isEmpty()) request.setAttribute(ACCOUNT_STATE_ATTRIBUTE, states.getFirst());
        if (states.isEmpty() || !"ACTIVE".equals(states.getFirst().status())) {
            var session = request.getSession(false);
            if (session != null) session.invalidate();
            SecurityContextHolder.clearContext();
            response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
            response.setContentType("application/json");
            response.getWriter().write("{\"error\":\"Authentication is required.\",\"code\":\"UNAUTHORIZED\"}");
            return;
        }

        // A session established before administrator unlock must not inherit the newly active account state.
        var session = request.getSession(false);
        if (states.getFirst().mustChangePassword() && session != null
                && !Boolean.TRUE.equals(session.getAttribute("IPGUARD_MUST_CHANGE_PASSWORD_AT_LOGIN"))) {
            session.invalidate();
            SecurityContextHolder.clearContext();
            response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
            response.setContentType("application/json");
            response.getWriter().write("{\"error\":\"Authentication is required.\",\"code\":\"UNAUTHORIZED\"}");
            return;
        }

        if (states.getFirst().mustChangePassword() && !isAllowedDuringRequiredChange(request)) {
            response.setStatus(HttpServletResponse.SC_FORBIDDEN);
            response.setContentType("application/json");
            response.getWriter().write("{\"error\":\"PASSWORD_CHANGE_REQUIRED\",\"code\":\"PASSWORD_CHANGE_REQUIRED\"}");
            return;
        }
        chain.doFilter(request, response);
    }

    private boolean isAllowedDuringRequiredChange(HttpServletRequest request) {
        String method = request.getMethod();
        String path = apiPath(request);
        return ("GET".equals(method) && "/api/auth/me".equals(path))
                || ("POST".equals(method) && "/api/auth/logout".equals(path))
                || ("POST".equals(method) && "/api/auth/complete-required-password-change".equals(path));
    }

    private String apiPath(HttpServletRequest request) {
        String requestUri = request.getRequestURI();
        String contextPath = request.getContextPath();
        return requestUri.substring(contextPath.length());
    }
}
