package com.ipguard.product.service;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Component;

import static com.ipguard.product.service.ProductApiExceptions.Forbidden;

/** Resolves permissions from active database assignments for every protected operation. */
@Component
public class GlobalPermissionAuthorizer {
    public record ReadScope(long userId, boolean global) { }
    public enum ResourceType { PORTFOLIO, PRODUCT, PATENT, PROTECTION_RECORD }

    private final JdbcTemplate jdbc;
    private final AuthorizationDenialAudit denialAudit;

    public GlobalPermissionAuthorizer(JdbcTemplate jdbc, AuthorizationDenialAudit denialAudit) {
        this.jdbc = jdbc;
        this.denialAudit = denialAudit;
    }

    /** Installation-wide access requires a live GLOBAL grant. */
    public long requireGlobal(Authentication authentication, String permission) {
        Long userId = activeUserId(authentication);
        if (userId == null || !hasGrant(userId, permission, "a.scope_type='GLOBAL'", new Object[0])) {
            denied(authentication, userId, permission, "GLOBAL", null, null);
            throw new Forbidden();
        }
        return userId;
    }

    /** Returns the caller identity and GLOBAL status for database-filtered list queries. */
    public ReadScope readScope(Authentication authentication) {
        Long userId = activeUserId(authentication);
        if (userId == null) {
            denied(authentication, null, "READ", "GLOBAL_OR_PORTFOLIO", null, null);
            throw new Forbidden();
        }
        boolean global = hasGrant(userId, "READ", "a.scope_type='GLOBAL'", new Object[0]);
        if (!global && !hasGrant(userId, "READ", "a.scope_type='PORTFOLIO'", new Object[0])) {
            denied(authentication, userId, "READ", "GLOBAL_OR_PORTFOLIO", null, null);
            throw new Forbidden();
        }
        return new ReadScope(userId, global);
    }

    /** A GLOBAL grant or a grant for this exact portfolio authorizes the operation. */
    public long requirePortfolio(Authentication authentication, String permission, long portfolioId) {
        Long userId = activeUserId(authentication);
        if (userId == null || !hasGrant(userId, permission,
                "(a.scope_type='GLOBAL' OR (a.scope_type='PORTFOLIO' AND a.portfolio_id=?))",
                new Object[]{portfolioId})) {
            denied(authentication, userId, permission, "PORTFOLIO", "PORTFOLIO", portfolioId);
            throw new Forbidden();
        }
        return userId;
    }

    /**
     * A portfolio grant authorizes a resource when that resource belongs to any granted
     * portfolio. The EXISTS predicate intentionally gives multiple grants union semantics.
     */
    public long requireResource(Authentication authentication, String permission,
                                ResourceType resourceType, long resourceId) {
        Long userId = activeUserId(authentication);
        String scopePredicate = switch (resourceType) {
            case PORTFOLIO -> "(a.scope_type='GLOBAL' OR (a.scope_type='PORTFOLIO' AND a.portfolio_id=?))";
            case PRODUCT -> "(a.scope_type='GLOBAL' OR (a.scope_type='PORTFOLIO' AND EXISTS (" +
                    "SELECT 1 FROM portfolio_product pp WHERE pp.portfolio_id=a.portfolio_id AND pp.product_id=?)))";
            case PATENT -> "(a.scope_type='GLOBAL' OR (a.scope_type='PORTFOLIO' AND EXISTS (" +
                    "SELECT 1 FROM portfolio_patent pp WHERE pp.portfolio_id=a.portfolio_id AND pp.patent_id=?)))";
            case PROTECTION_RECORD -> "(a.scope_type='GLOBAL' OR (a.scope_type='PORTFOLIO' AND EXISTS (" +
                    "SELECT 1 FROM protection_product pr JOIN portfolio_product pp ON pp.product_id=pr.product_id " +
                    "WHERE pr.protection_record_id=? AND pp.portfolio_id=a.portfolio_id)))";
        };
        if (userId == null || !hasGrant(userId, permission, scopePredicate, new Object[]{resourceId})) {
            denied(authentication, userId, permission, resourceType.name(), resourceType.name(), resourceId);
            throw new Forbidden();
        }
        return userId;
    }

    /** Used by URL authorization rules that must run before a controller is invoked. */
    public boolean hasGlobalPermission(Authentication authentication, String permission) {
        Long userId = activeUserId(authentication);
        if (userId != null && hasGrant(userId, permission, "a.scope_type='GLOBAL'", new Object[0])) return true;
        denied(authentication, userId, permission, "GLOBAL", null, null);
        return false;
    }

    private Long activeUserId(Authentication authentication) {
        if (authentication == null || !authentication.isAuthenticated() || authentication.getName() == null) {
            return null;
        }
        return jdbc.query("SELECT user_id FROM app_user WHERE email=? AND account_status='ACTIVE'",
                rs -> rs.next() ? rs.getLong(1) : null, authentication.getName());
    }

    private boolean hasGrant(long userId, String permission, String scopePredicate, Object[] scopeArguments) {
        String sql = "SELECT EXISTS (SELECT 1 FROM user_role_assignment a " +
                "JOIN role_permission rp ON rp.role_id=a.role_id " +
                "JOIN permission p ON p.permission_id=rp.permission_id " +
                "WHERE a.user_id=? AND " + scopePredicate + " " +
                "AND (a.expires_at IS NULL OR a.expires_at>UTC_TIMESTAMP(6)) " +
                "AND p.permission_key=?)";
        Object[] arguments = new Object[scopeArguments.length + 2];
        arguments[0] = userId;
        System.arraycopy(scopeArguments, 0, arguments, 1, scopeArguments.length);
        arguments[arguments.length - 1] = permission;
        Boolean granted = jdbc.queryForObject(sql, Boolean.class, arguments);
        return Boolean.TRUE.equals(granted);
    }

    private void denied(Authentication authentication, Long userId, String permission,
                        String scopeType, String resourceType, Long resourceId) {
        denialAudit.write(userId, authentication == null ? null : authentication.getName(), permission,
                scopeType, resourceType, resourceId);
    }
}
