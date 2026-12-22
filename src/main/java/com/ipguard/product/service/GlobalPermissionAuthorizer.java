package com.ipguard.product.service;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Component;

import java.util.List;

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
        if (userId == null || !hasResourcePermission(userId, permission, resourceType, resourceId)) {
            denied(authentication, userId, permission, resourceType.name(), resourceType.name(), resourceId);
            throw new Forbidden();
        }
        return userId;
    }

    /** Requires access to the identified matter and deliberately treats an unknown ID as forbidden. */
    public long requireMatter(Authentication authentication, String permission, long matterId) {
        Long userId = activeUserId(authentication);
        if (userId == null || !canAccessMatter(userId, permission, matterId)) {
            accessDenied(authentication, userId, "LEGAL_MATTER", matterId,
                    userId == null ? "INACTIVE_OR_UNKNOWN_ACTOR" : "TARGET_MISSING_OR_PERMISSION_REQUIRED");
            throw new Forbidden();
        }
        return userId;
    }

    /** Requires every non-null task context; linked patent/protection contexts remain independent. */
    public long requireTask(Authentication authentication, String permission, long taskId) {
        Long userId = activeUserId(authentication);
        Context context = userId == null ? null : taskContext(taskId);
        if (userId == null || context == null || !contextAllowed(userId, permission, context)) {
            accessDenied(authentication, userId, "TASK", taskId,
                    userId == null ? "INACTIVE_OR_UNKNOWN_ACTOR" : context == null
                            ? "TARGET_NOT_FOUND" : "CONTEXT_PERMISSION_REQUIRED");
            throw new Forbidden();
        }
        return userId;
    }

    /** Requires every deadline context plus every context of its linked task, if present. */
    public long requireDeadline(Authentication authentication, String permission, long deadlineId) {
        Long userId = activeUserId(authentication);
        DeadlineContext context = userId == null ? null : deadlineContext(deadlineId);
        boolean hasDeadlineContext = context != null && (context.taskId() != null ||
                context.context().matterId() != null || context.context().patentId() != null || context.context().protectionId() != null);
        boolean allowed = userId != null && hasDeadlineContext &&
                (context.context().matterId() == null && context.context().patentId() == null && context.context().protectionId() == null
                        || contextAllowed(userId, permission, context.context()));
        if (allowed && context.taskId() != null) {
            Context task = taskContext(context.taskId());
            allowed = task != null && contextAllowed(userId, permission, task);
        }
        if (!allowed) {
            accessDenied(authentication, userId, "DEADLINE", deadlineId,
                    userId == null ? "INACTIVE_OR_UNKNOWN_ACTOR" : context == null
                            ? "TARGET_NOT_FOUND" : "CONTEXT_PERMISSION_REQUIRED");
            throw new Forbidden();
        }
        return userId;
    }

    /** Current active principal for SQL-filtered lists. A caller with no grants gets no rows. */
    public Long queryUserId(Authentication authentication) {
        return activeUserId(authentication);
    }

    /** Effective installation-wide permissions, resolved with the same active grant rules as requireGlobal. */
    public List<String> globalPermissions(Authentication authentication) {
        Long userId = activeUserId(authentication);
        if (userId == null) return List.of();
        List<String> knownPermissions = jdbc.queryForList(
                "SELECT permission_key FROM permission ORDER BY permission_key", String.class);
        return knownPermissions.stream()
                .filter(permission -> hasGrant(userId, permission, "a.scope_type='GLOBAL'", new Object[0]))
                .toList();
    }

    /** SQL predicate for matter access. Bind user ID and permission with addMatterScopeArguments. */
    public String matterAccessPredicate(String matterAlias) {
        return "EXISTS (SELECT 1 FROM user_role_assignment a " +
                "JOIN role_permission rp ON rp.role_id=a.role_id " +
                "JOIN permission p ON p.permission_id=rp.permission_id " +
                "WHERE a.user_id=? AND p.permission_key=? " +
                "AND (a.expires_at IS NULL OR a.expires_at>UTC_TIMESTAMP(6)) AND (" +
                "a.scope_type='GLOBAL' OR " +
                "(a.scope_type='MATTER' AND a.matter_id=" + matterAlias + ".matter_id) OR " +
                "(a.scope_type='PORTFOLIO' AND (" +
                "EXISTS (SELECT 1 FROM matter_product mp JOIN portfolio_product pp ON pp.product_id=mp.product_id " +
                "WHERE mp.matter_id=" + matterAlias + ".matter_id AND pp.portfolio_id=a.portfolio_id) OR " +
                "EXISTS (SELECT 1 FROM matter_patent mp JOIN portfolio_patent pp ON pp.patent_id=mp.patent_id " +
                "WHERE mp.matter_id=" + matterAlias + ".matter_id AND pp.portfolio_id=a.portfolio_id)))))";
    }

    public void addMatterScopeArguments(List<Object> arguments, long userId, String permission) {
        arguments.add(userId);
        arguments.add(permission);
    }

    /** SQL predicate for portfolio/global authorization of a context column. */
    public String resourceAccessPredicate(String resourceIdExpression, ResourceType resourceType) {
        String portfolioMembership = switch (resourceType) {
            case PORTFOLIO -> "a.portfolio_id=" + resourceIdExpression;
            case PRODUCT -> "EXISTS (SELECT 1 FROM portfolio_product pp WHERE pp.portfolio_id=a.portfolio_id " +
                    "AND pp.product_id=" + resourceIdExpression + ")";
            case PATENT -> "EXISTS (SELECT 1 FROM portfolio_patent pp WHERE pp.portfolio_id=a.portfolio_id " +
                    "AND pp.patent_id=" + resourceIdExpression + ")";
            case PROTECTION_RECORD -> "EXISTS (SELECT 1 FROM protection_product pr JOIN portfolio_product pp " +
                    "ON pp.product_id=pr.product_id WHERE pp.portfolio_id=a.portfolio_id " +
                    "AND pr.protection_record_id=" + resourceIdExpression + ")";
        };
        return "EXISTS (SELECT 1 FROM user_role_assignment a " +
                "JOIN role_permission rp ON rp.role_id=a.role_id " +
                "JOIN permission p ON p.permission_id=rp.permission_id " +
                "WHERE a.user_id=? AND p.permission_key=? " +
                "AND (a.expires_at IS NULL OR a.expires_at>UTC_TIMESTAMP(6)) " +
                "AND (a.scope_type='GLOBAL' OR (a.scope_type='PORTFOLIO' AND " + portfolioMembership + ")))";
    }

    public void addResourceScopeArguments(List<Object> arguments, long userId, String permission) {
        arguments.add(userId);
        arguments.add(permission);
    }

    /** Full SQL predicate for one matter, reused by item checks and list filtering. */
    private boolean canAccessMatter(long userId, String permission, long matterId) {
        String sql = "SELECT EXISTS (SELECT 1 FROM legal_matter m WHERE m.matter_id=? AND " +
                matterAccessPredicate("m") + ")";
        return Boolean.TRUE.equals(jdbc.queryForObject(sql, Boolean.class, matterId, userId, permission));
    }

    private boolean hasResourcePermission(long userId, String permission, ResourceType type, long resourceId) {
        String scopePredicate = switch (type) {
            case PORTFOLIO -> "(a.scope_type='GLOBAL' OR (a.scope_type='PORTFOLIO' AND a.portfolio_id=?))";
            case PRODUCT -> "(a.scope_type='GLOBAL' OR (a.scope_type='PORTFOLIO' AND EXISTS (" +
                    "SELECT 1 FROM portfolio_product pp WHERE pp.portfolio_id=a.portfolio_id AND pp.product_id=?)))";
            case PATENT -> "(a.scope_type='GLOBAL' OR (a.scope_type='PORTFOLIO' AND EXISTS (" +
                    "SELECT 1 FROM portfolio_patent pp WHERE pp.portfolio_id=a.portfolio_id AND pp.patent_id=?)))";
            case PROTECTION_RECORD -> "(a.scope_type='GLOBAL' OR (a.scope_type='PORTFOLIO' AND EXISTS (" +
                    "SELECT 1 FROM protection_product pr JOIN portfolio_product pp ON pp.product_id=pr.product_id " +
                    "WHERE pr.protection_record_id=? AND pp.portfolio_id=a.portfolio_id)))";
        };
        return hasGrant(userId, permission, scopePredicate, new Object[]{resourceId});
    }

    private boolean contextAllowed(long userId, String permission, Context context) {
        if (context.matterId() == null && context.patentId() == null && context.protectionId() == null) return false;
        return (context.matterId() == null || canAccessMatter(userId, permission, context.matterId())) &&
                (context.patentId() == null || hasResourcePermission(userId, permission, ResourceType.PATENT, context.patentId())) &&
                (context.protectionId() == null || hasResourcePermission(userId, permission,
                        ResourceType.PROTECTION_RECORD, context.protectionId()));
    }

    private Context taskContext(long taskId) {
        return jdbc.query("SELECT matter_id,patent_id,protection_record_id FROM task WHERE task_id=?",
                rs -> rs.next() ? new Context((Long) rs.getObject("matter_id"), (Long) rs.getObject("patent_id"),
                        (Long) rs.getObject("protection_record_id")) : null, taskId);
    }

    private DeadlineContext deadlineContext(long deadlineId) {
        return jdbc.query("SELECT matter_id,patent_id,protection_record_id,task_id FROM deadline WHERE deadline_id=?",
                rs -> rs.next() ? new DeadlineContext(new Context((Long) rs.getObject("matter_id"),
                        (Long) rs.getObject("patent_id"), (Long) rs.getObject("protection_record_id")),
                        (Long) rs.getObject("task_id")) : null, deadlineId);
    }

    private void accessDenied(Authentication authentication, Long userId, String entityType, long entityId, String reason) {
        denialAudit.writeAccessDenied(userId, authentication == null ? null : authentication.getName(),
                entityType, entityId, reason);
    }

    private record Context(Long matterId, Long patentId, Long protectionId) { }
    private record DeadlineContext(Context context, Long taskId) { }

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
