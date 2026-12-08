package com.ipguard.admin;

import com.ipguard.admin.RoleAssignmentModels.CreateRoleAssignmentRequest;
import com.ipguard.admin.RoleAssignmentModels.RoleAssignmentResponse;
import com.ipguard.product.service.AuditEventWriter;
import com.ipguard.product.service.GlobalPermissionAuthorizer;
import com.ipguard.product.service.ProductApiExceptions.BadRequest;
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
import java.util.List;
import java.util.Set;
import java.util.TimeZone;
import java.util.stream.Collectors;

@Service
public class RoleAssignmentAdminService {
    private static final Set<String> ASSIGNABLE_ROLES = Set.of("IP_ANALYST", "EXEC_VIEWER");
    private static final Set<String> PROHIBITED_PERMISSIONS = Set.of("ADMINISTER", "VERIFY", "APPROVE");

    private final JdbcTemplate jdbc;
    private final GlobalPermissionAuthorizer authorizer;
    private final AuditEventWriter audit;

    public RoleAssignmentAdminService(JdbcTemplate jdbc, GlobalPermissionAuthorizer authorizer, AuditEventWriter audit) {
        this.jdbc = jdbc;
        this.authorizer = authorizer;
        this.audit = audit;
    }

    @Transactional
    public RoleAssignmentResponse create(long userId, CreateRoleAssignmentRequest request,
                                         Authentication authentication) {
        long actorId = authorizer.requireGlobal(authentication, "ADMINISTER");
        String targetEmail = jdbc.query("SELECT email FROM app_user WHERE user_id=? AND account_status='ACTIVE'",
                rs -> rs.next() ? rs.getString(1) : null, userId);
        if (targetEmail == null) throw new NotFound("Active user", userId);

        String roleKey = request.roleKey().trim().toUpperCase(java.util.Locale.ROOT);
        if (!ASSIGNABLE_ROLES.contains(roleKey)) {
            throw new BadRequest("This role cannot be assigned through the portfolio role assignment endpoint.",
                    "ROLE_NOT_ASSIGNABLE");
        }
        Long roleId = jdbc.query("SELECT role_id FROM role WHERE role_key=?", rs -> rs.next() ? rs.getLong(1) : null, roleKey);
        if (roleId == null) throw new NotFound("Role", roleKey);

        List<String> targetPermissions = jdbc.query("SELECT p.permission_key FROM role_permission rp " +
                        "JOIN permission p ON p.permission_id=rp.permission_id WHERE rp.role_id=? ORDER BY p.permission_key",
                (rs, row) -> rs.getString(1), roleId);
        if (targetPermissions.stream().anyMatch(PROHIBITED_PERMISSIONS::contains)) {
            throw new BadRequest("Roles with administration, verification, or approval permissions cannot be granted here.",
                    "ROLE_NOT_ASSIGNABLE");
        }
        Set<String> actorPermissions = jdbc.query("SELECT DISTINCT p.permission_key FROM user_role_assignment a " +
                        "JOIN role_permission rp ON rp.role_id=a.role_id JOIN permission p ON p.permission_id=rp.permission_id " +
                        "WHERE a.user_id=? AND a.scope_type='GLOBAL' AND (a.expires_at IS NULL OR a.expires_at>UTC_TIMESTAMP(6))",
                (rs, row) -> rs.getString(1), actorId).stream().collect(Collectors.toSet());
        if (!actorPermissions.containsAll(targetPermissions)) {
            throw new BadRequest("The requested role would grant permissions the administrator does not hold globally.",
                    "ROLE_PRIVILEGE_ESCALATION");
        }

        Boolean activePortfolio = jdbc.query("SELECT status='ACTIVE' FROM portfolio WHERE portfolio_id=?",
                rs -> rs.next() ? rs.getBoolean(1) : null, request.portfolioId());
        if (activePortfolio == null) throw new NotFound("Portfolio", request.portfolioId());
        if (!activePortfolio) throw new BadRequest("Role assignments require an active portfolio.", "INVALID_PORTFOLIO");
        if (request.expiresAt() != null && !request.expiresAt().isAfter(Instant.now())) {
            throw new BadRequest("expiresAt must be in the future.", "INVALID_ASSIGNMENT_EXPIRY");
        }

        GeneratedKeyHolder key = new GeneratedKeyHolder();
        jdbc.update(connection -> {
            PreparedStatement statement = connection.prepareStatement("INSERT INTO user_role_assignment " +
                    "(user_id,role_id,portfolio_id,matter_id,scope_type,expires_at,granted_by_user_id) " +
                    "VALUES (?,?,?,NULL,'PORTFOLIO',?,?)", Statement.RETURN_GENERATED_KEYS);
            statement.setLong(1, userId);
            statement.setLong(2, roleId);
            statement.setLong(3, request.portfolioId());
            if (request.expiresAt() == null) statement.setTimestamp(4, null);
            else statement.setTimestamp(4, Timestamp.from(request.expiresAt()), utcCalendar());
            statement.setLong(5, actorId);
            return statement;
        }, key);
        long assignmentId = key.getKey().longValue();
        RoleAssignmentResponse response = findAssignment(assignmentId);
        audit.write(actorId, "USER_ROLE_ASSIGNMENT", assignmentId, "ROLE_ASSIGNMENT_CREATED", null,
                new AssignmentAuditDetails(response, actorId));
        return response;
    }

    @Transactional
    public void revoke(long assignmentId, Authentication authentication) {
        long actorId = authorizer.requireGlobal(authentication, "ADMINISTER");
        RoleAssignmentResponse before = findAssignmentForUpdate(assignmentId);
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
        String sql = "SELECT a.assignment_id,a.user_id,u.email,r.role_key,a.scope_type,a.portfolio_id," +
                "a.expires_at,a.granted_by_user_id,a.granted_at FROM user_role_assignment a " +
                "JOIN app_user u ON u.user_id=a.user_id JOIN role r ON r.role_id=a.role_id " +
                "WHERE a.assignment_id=?" + (lock ? " FOR UPDATE" : "");
        List<RoleAssignmentResponse> rows = jdbc.query(sql, (rs, row) -> new RoleAssignmentResponse(
                rs.getLong("assignment_id"), rs.getLong("user_id"), rs.getString("email"),
                rs.getString("role_key"), rs.getString("scope_type"), rs.getLong("portfolio_id"),
                rs.getTimestamp("expires_at", utcCalendar()) == null ? null
                        : rs.getTimestamp("expires_at", utcCalendar()).toInstant(),
                rs.getLong("granted_by_user_id"), rs.getTimestamp("granted_at", utcCalendar()).toInstant()), assignmentId);
        if (rows.isEmpty()) throw new NotFound("Role assignment", assignmentId);
        return rows.getFirst();
    }

    private record AssignmentAuditDetails(RoleAssignmentResponse assignment, long actorUserId) { }

    private Calendar utcCalendar() {
        return Calendar.getInstance(TimeZone.getTimeZone("UTC"));
    }
}
