package com.ipguard.product.service;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Component;
import static com.ipguard.product.service.ProductApiExceptions.Forbidden;

@Component
public class GlobalPermissionAuthorizer {
    private final JdbcTemplate jdbc;

    public GlobalPermissionAuthorizer(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    /** Central scope decision point. Extend this method with PORTFOLIO grants when scoped access is introduced. */
    public long requireGlobal(Authentication authentication, String permission) {
        if (authentication == null || !authentication.isAuthenticated() || authentication.getName() == null) {
            throw new Forbidden();
        }
        var users = jdbc.query("SELECT user_id FROM app_user WHERE email=? AND account_status='ACTIVE'",
                (rs, row) -> rs.getLong(1), authentication.getName());
        if (users.isEmpty()) throw new Forbidden();
        long userId = users.getFirst();
        Boolean granted = jdbc.queryForObject("SELECT EXISTS (" +
                        "SELECT 1 FROM user_role_assignment a " +
                        "JOIN role_permission rp ON rp.role_id=a.role_id " +
                        "JOIN permission p ON p.permission_id=rp.permission_id " +
                        "WHERE a.user_id=? AND a.scope_type='GLOBAL' " +
                        "AND (a.expires_at IS NULL OR a.expires_at>UTC_TIMESTAMP(6)) " +
                        "AND p.permission_key=?)", Boolean.class, userId, permission);
        if (!Boolean.TRUE.equals(granted) || !authentication.getAuthorities().stream()
                .anyMatch(authority -> permission.equals(authority.getAuthority()))) {
            throw new Forbidden();
        }
        return userId;
    }
}
