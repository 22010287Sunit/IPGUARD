package com.ipguard.admin;

import com.ipguard.admin.RoleAssignmentModels.CreateRoleAssignmentRequest;
import com.ipguard.admin.RoleAssignmentModels.RoleAssignmentResponse;
import com.ipguard.admin.RoleAssignmentModels.RoleAssignmentOptionsResponse;
import com.ipguard.product.service.AuditEventWriter;
import com.ipguard.product.service.GlobalPermissionAuthorizer;
import com.ipguard.product.service.ProductApiExceptions.BadRequest;
import com.ipguard.product.service.ProductApiExceptions.Conflict;
import com.ipguard.product.service.ProductApiExceptions.Forbidden;
import com.ipguard.product.service.ProductApiExceptions.NotFound;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.stereotype.Service;
import org.springframework.security.core.Authentication;
import org.springframework.transaction.annotation.Transactional;

import java.sql.PreparedStatement;
import java.sql.Statement;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.Calendar;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TimeZone;

@Service
public class RoleAssignmentAdminService {
    // A live global ADMINISTER grant delegates only these explicitly supported role/scope pairs.
    private static final Map<String, List<String>> GRANTABLE_ROLES_BY_SCOPE = Map.of(
            "GLOBAL", List.of("IP_MANAGER", "LEGAL_REVIEWER", "EXEC_VIEWER", "ADMIN"),
            "PORTFOLIO", List.of("IP_MANAGER", "IP_ANALYST", "LEGAL_REVIEWER", "EXEC_VIEWER"),
            "MATTER", List.of("COUNSEL", "IP_MANAGER", "LEGAL_REVIEWER", "IP_ANALYST"));

    private final JdbcTemplate jdbc;
    private final GlobalPermissionAuthorizer authorizer;
    private final AuditEventWriter audit;

    public RoleAssignmentAdminService(JdbcTemplate jdbc, GlobalPermissionAuthorizer authorizer, AuditEventWriter audit) {
        this.jdbc = jdbc;
        this.authorizer = authorizer;
        this.audit = audit;
    }

    public RoleAssignmentOptionsResponse grantableRoles(Authentication authentication) {
        authorizer.requireGlobal(authentication, "ADMINISTER");
        LinkedHashMap<String, List<String>> rolesByScope = new LinkedHashMap<>(GRANTABLE_ROLES_BY_SCOPE);
        return new RoleAssignmentOptionsResponse(rolesByScope);
    }

    @Transactional
    public RoleAssignmentResponse create(long userId, CreateRoleAssignmentRequest request,
                                         Authentication authentication) {
        String targetEmail = jdbc.query("SELECT email FROM app_user WHERE user_id=? AND account_status='ACTIVE' FOR UPDATE",
                rs -> rs.next() ? rs.getString(1) : null, userId);
        if (targetEmail == null) throw new NotFound("Active user", userId);
        long actorId = authorizer.requireGlobal(authentication, "ADMINISTER");
        if (actorId == userId) throw new Forbidden();

        String roleKey = request.roleKey().trim().toUpperCase(java.util.Locale.ROOT);
        if (request.matterId() != null && request.scopeType() != null && !request.scopeType().isBlank() &&
                !request.scopeType().trim().equalsIgnoreCase("MATTER"))
            throw new BadRequest("matterId requires MATTER scope.", "INVALID_ROLE_SCOPE");
        // Preserve the existing API contract: portfolioId determines portfolio scope.
        // Global assignments have no portfolioId and must explicitly request GLOBAL scope.
        String scopeType = request.matterId() != null ? "MATTER" : request.portfolioId() != null
                ? "PORTFOLIO" : request.scopeType().trim().toUpperCase(java.util.Locale.ROOT);
        List<String> grantableRoles = GRANTABLE_ROLES_BY_SCOPE.get(scopeType);
        boolean allowed = grantableRoles != null && grantableRoles.contains(roleKey);
        if (!allowed) throw new BadRequest("The requested role and scope combination is not assignable.", "ROLE_NOT_ASSIGNABLE");
        if (request.matterId() != null && request.portfolioId() != null)
            throw new BadRequest("Matter-scoped assignments cannot specify portfolioId.", "INVALID_ROLE_SCOPE");
        if (request.matterId() != null && !scopeType.equals("MATTER"))
            throw new BadRequest("Only matter-scoped assignments may specify matterId.", "INVALID_ROLE_SCOPE");
        if (scopeType.equals("MATTER") && request.matterId() == null)
            throw new BadRequest("Matter-scoped assignments require matterId.", "INVALID_ROLE_SCOPE");
        if (request.portfolioId() != null && !scopeType.equals("PORTFOLIO"))
            throw new BadRequest("Only portfolio-scoped assignments may specify portfolioId.", "INVALID_ROLE_SCOPE");
        if (scopeType.equals("PORTFOLIO") && request.portfolioId() == null)
            throw new BadRequest("Portfolio-scoped assignments require portfolioId.", "INVALID_ROLE_SCOPE");
        if (scopeType.equals("GLOBAL") && (request.portfolioId() != null || request.matterId() != null))
            throw new BadRequest("Global assignments cannot specify a scoped record ID.", "INVALID_ROLE_SCOPE");
        Long roleId = jdbc.query("SELECT role_id FROM role WHERE role_key=?", rs -> rs.next() ? rs.getLong(1) : null, roleKey);
        if (roleId == null) throw new NotFound("Role", roleKey);

        if (scopeType.equals("PORTFOLIO")) {
            Boolean activePortfolio = jdbc.query("SELECT status='ACTIVE' FROM portfolio WHERE portfolio_id=?",
                    rs -> rs.next() ? rs.getBoolean(1) : null, request.portfolioId());
            if (activePortfolio == null) throw new NotFound("Portfolio", request.portfolioId());
            if (!activePortfolio) throw new BadRequest("Role assignments require an active portfolio.", "INVALID_PORTFOLIO");
        }
        if (scopeType.equals("MATTER") && jdbc.queryForObject("SELECT COUNT(*) FROM legal_matter WHERE matter_id=?",
                Integer.class, request.matterId()) == 0) throw new NotFound("Legal matter", request.matterId());
        if (request.expiresAt() != null && !request.expiresAt().isAfter(Instant.now())) {
            throw new BadRequest("expiresAt must be in the future.", "INVALID_ASSIGNMENT_EXPIRY");
        }

        long scopeResourceId = scopeType.equals("GLOBAL") ? 0
                : scopeType.equals("PORTFOLIO") ? request.portfolioId() : request.matterId();
        if (hasActiveAssignment(userId, roleId, scopeType, scopeResourceId)) {
            throw duplicateAssignment();
        }

        GeneratedKeyHolder key = new GeneratedKeyHolder();
        jdbc.update(connection -> {
            PreparedStatement statement = connection.prepareStatement("INSERT INTO user_role_assignment " +
                    "(user_id,role_id,portfolio_id,matter_id,scope_type,expires_at,granted_by_user_id) " +
                    "VALUES (?,?,?,?,?,?,?)", Statement.RETURN_GENERATED_KEYS);
            statement.setLong(1, userId);
            statement.setLong(2, roleId);
            if (request.portfolioId() == null) statement.setNull(3, java.sql.Types.BIGINT);
            else statement.setLong(3, request.portfolioId());
            if (request.matterId() == null) statement.setNull(4, java.sql.Types.BIGINT);
            else statement.setLong(4, request.matterId());
            statement.setString(5, scopeType);
            if (request.expiresAt() == null) statement.setTimestamp(6, null);
            else statement.setTimestamp(6, Timestamp.from(request.expiresAt()), utcCalendar());
            statement.setLong(7, actorId);
            return statement;
        }, key);
        long assignmentId = key.getKey().longValue();
        RoleAssignmentResponse response = findAssignment(assignmentId);
        audit.write(actorId, "USER_ROLE_ASSIGNMENT", assignmentId, "ROLE_ASSIGNMENT_CREATED", null,
                new AssignmentAuditDetails(response, actorId));
        return response;
    }

    @Transactional
    public long targetUserId(long assignmentId) {
        Long targetId = jdbc.query("SELECT user_id FROM user_role_assignment WHERE assignment_id=?",
                rs -> rs.next() ? rs.getLong(1) : null, assignmentId);
        if (targetId == null) throw new NotFound("Role assignment", assignmentId);
        return targetId;
    }

    @Transactional
    public void revoke(long targetUserId, long assignmentId, Authentication authentication) {
        Long lockedTarget = jdbc.query("SELECT user_id FROM app_user WHERE user_id=? FOR UPDATE",
                rs -> rs.next() ? rs.getLong(1) : null, targetUserId);
        if (lockedTarget == null) throw new NotFound("Role assignment", assignmentId);
        long actorId = authorizer.requireGlobal(authentication, "ADMINISTER");
        RoleAssignmentResponse before = findAssignmentForUpdate(assignmentId);
        if (before.targetUserId() != targetUserId) throw new NotFound("Role assignment", assignmentId);
        if (before.roleKey().equals("ADMIN") && before.scopeType().equals("GLOBAL") &&
                countOtherActiveGlobalAdmins(assignmentId) == 0)
            throw new com.ipguard.product.service.ProductApiExceptions.Conflict(
                    "The last valid global administrator assignment cannot be revoked.", "LAST_GLOBAL_ADMIN");
        jdbc.update("DELETE FROM user_role_assignment WHERE assignment_id=?", assignmentId);
        audit.write(actorId, "USER_ROLE_ASSIGNMENT", assignmentId, "ROLE_ASSIGNMENT_REVOKED",
                new AssignmentAuditDetails(before, actorId), null);
    }

    private RoleAssignmentResponse findAssignment(long assignmentId) {
        return assignmentQuery(assignmentId, false);
    }

    private RoleAssignmentResponse findAssignmentForUpdate(long assignmentId) {
        return assignmentQuery(assignmentId, true);
    }

    private RoleAssignmentResponse assignmentQuery(long assignmentId, boolean lock) {
        String sql = "SELECT a.assignment_id,a.user_id,u.email,r.role_key,a.scope_type,a.portfolio_id,a.matter_id," +
                "a.expires_at,a.granted_by_user_id,a.granted_at FROM user_role_assignment a " +
                "JOIN app_user u ON u.user_id=a.user_id JOIN role r ON r.role_id=a.role_id " +
                "WHERE a.assignment_id=?" + (lock ? " FOR UPDATE" : "");
        List<RoleAssignmentResponse> rows = jdbc.query(sql, (rs, row) -> new RoleAssignmentResponse(
                rs.getLong("assignment_id"), rs.getLong("user_id"), rs.getString("email"),
                rs.getString("role_key"), rs.getString("scope_type"), (Long) rs.getObject("portfolio_id"),
                (Long) rs.getObject("matter_id"),
                rs.getTimestamp("expires_at", utcCalendar()) == null ? null
                        : rs.getTimestamp("expires_at", utcCalendar()).toInstant(),
                rs.getLong("granted_by_user_id"), rs.getTimestamp("granted_at", utcCalendar()).toInstant()), assignmentId);
        if (rows.isEmpty()) throw new NotFound("Role assignment", assignmentId);
        return rows.getFirst();
    }

    private int countOtherActiveGlobalAdmins(long assignmentId) {
        return jdbc.queryForObject("SELECT COUNT(DISTINCT u.user_id) FROM app_user u " +
                "JOIN user_role_assignment a ON a.user_id=u.user_id JOIN role r ON r.role_id=a.role_id " +
                "WHERE u.account_status='ACTIVE' AND a.assignment_id<>? AND a.scope_type='GLOBAL' " +
                "AND a.portfolio_id IS NULL AND a.matter_id IS NULL AND r.role_key='ADMIN' " +
                "AND (a.expires_at IS NULL OR a.expires_at>UTC_TIMESTAMP(6))", Integer.class, assignmentId);
    }

    private boolean hasActiveAssignment(long userId, long roleId, String scopeType, long scopeResourceId) {
        return !activeAssignmentIds(userId, roleId, scopeType, scopeResourceId).isEmpty();
    }

    private List<Long> activeAssignmentIds(long userId, long roleId, String scopeType, long scopeResourceId) {
        String scopePredicate = switch (scopeType) {
            case "GLOBAL" -> "a.portfolio_id IS NULL AND a.matter_id IS NULL";
            case "PORTFOLIO" -> "a.portfolio_id=? AND a.matter_id IS NULL";
            case "MATTER" -> "a.matter_id=? AND a.portfolio_id IS NULL";
            default -> throw new IllegalStateException("Unexpected validated role scope: " + scopeType);
        };
        Object[] parameters = scopeType.equals("GLOBAL")
                ? new Object[]{userId, roleId}
                : new Object[]{userId, roleId, scopeResourceId};
        return jdbc.query("SELECT a.assignment_id FROM user_role_assignment a " +
                "WHERE a.user_id=? AND a.role_id=? AND a.scope_type='" + scopeType + "' AND " + scopePredicate + " " +
                "AND (a.expires_at IS NULL OR a.expires_at>UTC_TIMESTAMP(6)) ORDER BY a.assignment_id FOR UPDATE",
                (rs, row) -> rs.getLong(1), parameters);
    }

    private Conflict duplicateAssignment() {
        return new Conflict("This user already has this role at the selected scope.", "DUPLICATE_ROLE_ASSIGNMENT");
    }

    private record AssignmentAuditDetails(RoleAssignmentResponse assignment, long actorUserId) { }

    private Calendar utcCalendar() {
        return Calendar.getInstance(TimeZone.getTimeZone("UTC"));
    }
}
