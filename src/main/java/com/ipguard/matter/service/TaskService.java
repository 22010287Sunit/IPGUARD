package com.ipguard.matter.service;

import com.ipguard.matter.api.TaskApiModels.*;
import com.ipguard.product.api.ProductApiModels.PageResponse;
import com.ipguard.product.service.AuditEventWriter;
import com.ipguard.product.service.GlobalPermissionAuthorizer;
import com.ipguard.product.service.GlobalPermissionAuthorizer.ResourceType;
import com.ipguard.product.service.ProductApiExceptions.BadRequest;
import com.ipguard.product.service.ProductApiExceptions.Conflict;
import com.ipguard.product.service.ProductApiExceptions.NotFound;
import com.ipguard.repository.identity.AppUserRepository;
import com.ipguard.repository.identity.AppUserRepository.OwnerOption;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.data.domain.PageRequest;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.sql.PreparedStatement;
import java.sql.Statement;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TimeZone;

@Service
public class TaskService {
    private static final List<String> PRIORITIES = List.of("LOW", "MEDIUM", "HIGH");
    private static final List<String> STATUSES = List.of("OPEN", "IN_PROGRESS", "BLOCKED", "COMPLETED", "CANCELLED");
    private final JdbcTemplate jdbc;
    private final GlobalPermissionAuthorizer authorizer;
    private final AuditEventWriter audit;
    private final AppUserRepository users;

    public TaskService(JdbcTemplate jdbc, GlobalPermissionAuthorizer authorizer, AuditEventWriter audit,
                       AppUserRepository users) {
        this.jdbc = jdbc; this.authorizer = authorizer; this.audit = audit; this.users = users;
    }

    @Transactional(readOnly = true)
    public PageResponse<TaskAssigneeOptionResponse> assigneeOptions(long taskId, int page, int size,
            Authentication authentication) {
        authorizer.requireTask(authentication, "CREATE_EDIT", taskId);
        validatePage(page, size);
        var result = users.findByAccountStatusOrderByDisplayNameAscUserIdAsc("ACTIVE", PageRequest.of(page, size));
        List<TaskAssigneeOptionResponse> content = result.getContent().stream()
                .map((OwnerOption user) -> new TaskAssigneeOptionResponse(
                        user.getUserId(), user.getDisplayName(), user.getEmail()))
                .toList();
        return new PageResponse<>(content, result.getNumber(), result.getSize(), result.getTotalElements(),
                result.getTotalPages());
    }

    @Transactional
    public TaskResponse create(CreateTaskRequest request, Authentication authentication) {
        long actor = authorizer.queryUserId(authentication) == null ?
                authorizer.requireGlobal(authentication, "CREATE_EDIT") : authorizer.queryUserId(authentication);
        validateContexts(request.matterId(), request.patentId(), request.protectionRecordId(), authentication, "CREATE_EDIT");
        validatePriority(request.priority());
        GeneratedKeyHolder key = new GeneratedKeyHolder();
        jdbc.update(connection -> {
            PreparedStatement ps = connection.prepareStatement("INSERT INTO task " +
                    "(matter_id,patent_id,protection_record_id,title,description,status,priority,created_by_user_id) " +
                    "VALUES (?,?,?,?,?,'OPEN',?,?)", Statement.RETURN_GENERATED_KEYS);
            nullableLong(ps, 1, request.matterId()); nullableLong(ps, 2, request.patentId());
            nullableLong(ps, 3, request.protectionRecordId()); ps.setString(4, request.title().trim());
            ps.setString(5, clean(request.description())); ps.setString(6, normalize(request.priority())); ps.setLong(7, actor);
            return ps;
        }, key);
        long id = key.getKey().longValue();
        TaskResponse after = find(id);
        audit.write(actor, "TASK", id, "TASK_CREATED", null, after);
        return after;
    }

    @Transactional(readOnly = true)
    public PageResponse<TaskResponse> list(int page, int size, Long matterId, String status, Long assignee,
                                            Authentication authentication) {
        validatePage(page, size);
        if (status != null) validateEnum(status, STATUSES, "INVALID_TASK_STATUS");
        Long userId = authorizer.queryUserId(authentication);
        List<Object> args = new ArrayList<>();
        StringBuilder where = new StringBuilder(" WHERE ").append(accessSql("t", args, userId == null ? 0L : userId, "READ"));
        if (matterId != null) { where.append(" AND t.matter_id=?"); args.add(matterId); }
        if (status != null) { where.append(" AND t.status=?"); args.add(normalize(status)); }
        if (assignee != null) {
            where.append(" AND EXISTS (SELECT 1 FROM task_assignee ta WHERE ta.task_id=t.task_id AND ta.user_id=? AND ta.assignment_status='ACTIVE')");
            args.add(assignee);
        }
        Long count = jdbc.queryForObject("SELECT COUNT(*) FROM task t" + where, Long.class, args.toArray());
        args.add(size); args.add((long) page * size);
        List<TaskResponse> content = jdbc.query("SELECT " + COLUMNS + " FROM task t" + where +
                " ORDER BY t.created_at DESC,t.task_id DESC LIMIT ? OFFSET ?", this::map, args.toArray());
        return new PageResponse<>(content, page, size, count == null ? 0 : count,
                (int) Math.ceil((count == null ? 0 : count) / (double) size));
    }

    @Transactional(readOnly = true)
    public TaskResponse get(long id, Authentication authentication) {
        authorizer.requireTask(authentication, "READ", id);
        return find(id);
    }

    @Transactional
    public TaskResponse update(long id, UpdateTaskRequest request, Authentication authentication) {
        long actor = authorizer.requireTask(authentication, "CREATE_EDIT", id);
        validatePriority(request.priority());
        TaskResponse before = findForUpdate(id);
        jdbc.update("UPDATE task SET title=?,description=?,priority=? WHERE task_id=?",
                request.title().trim(), clean(request.description()), normalize(request.priority()), id);
        TaskResponse after = find(id);
        audit.write(actor, "TASK", id, "TASK_UPDATED", before, after);
        return after;
    }

    @Transactional
    public TaskResponse transition(long id, String requested, Authentication authentication) {
        long actor = authorizer.requireTask(authentication, "CREATE_EDIT", id);
        validateEnum(requested, STATUSES, "INVALID_TASK_STATUS");
        String target = normalize(requested);
        TaskResponse before = findForUpdate(id);
        boolean valid = switch (before.status()) {
            case "OPEN" -> target.equals("IN_PROGRESS") || target.equals("CANCELLED");
            case "IN_PROGRESS" -> target.equals("BLOCKED") || target.equals("COMPLETED") || target.equals("CANCELLED");
            case "BLOCKED" -> target.equals("IN_PROGRESS") || target.equals("CANCELLED");
            default -> false;
        };
        if (!valid) throw new Conflict("The requested task status transition is not allowed.", "INVALID_TASK_TRANSITION");
        if (target.equals("COMPLETED")) jdbc.update("UPDATE task SET status=?,completed_at=UTC_TIMESTAMP(6) WHERE task_id=?", target, id);
        else jdbc.update("UPDATE task SET status=? WHERE task_id=?", target, id);
        TaskResponse after = find(id);
        audit.write(actor, "TASK", id, "TASK_STATUS_CHANGED", before, after);
        return after;
    }

    @Transactional
    public TaskResponse addAssignee(long taskId, long userId, Authentication authentication) {
        long actor = authorizer.requireTask(authentication, "CREATE_EDIT", taskId);
        Boolean active = jdbc.query("SELECT account_status='ACTIVE' FROM app_user WHERE user_id=?",
                rs -> rs.next() ? rs.getBoolean(1) : null, userId);
        if (active == null) throw new NotFound("User", userId);
        if (!active) throw new BadRequest("Task assignees must be active users.", "INACTIVE_TASK_ASSIGNEE");
        Map<String, Object> before = assigneeSnapshot(taskId, userId);
        jdbc.update("INSERT INTO task_assignee(task_id,user_id,assigned_by_user_id,assigned_at,assignment_status) " +
                        "VALUES (?,?,?,UTC_TIMESTAMP(6),'ACTIVE') ON DUPLICATE KEY UPDATE " +
                        "assigned_by_user_id=VALUES(assigned_by_user_id),assigned_at=VALUES(assigned_at),assignment_status='ACTIVE'",
                taskId, userId, actor);
        Map<String, Object> after = assigneeSnapshot(taskId, userId);
        audit.write(actor, "TASK_ASSIGNEE", taskId, before == null ? "TASK_ASSIGNEE_ADDED" : "TASK_ASSIGNEE_REACTIVATED", before, after);
        return find(taskId);
    }

    @Transactional
    public void removeAssignee(long taskId, long userId, Authentication authentication) {
        long actor = authorizer.requireTask(authentication, "CREATE_EDIT", taskId);
        Map<String, Object> before = assigneeSnapshot(taskId, userId);
        if (before == null) throw new NotFound("Task assignee", userId);
        jdbc.update("UPDATE task_assignee SET assignment_status='REMOVED',assigned_by_user_id=?,assigned_at=UTC_TIMESTAMP(6) " +
                "WHERE task_id=? AND user_id=?", actor, taskId, userId);
        Map<String, Object> after = assigneeSnapshot(taskId, userId);
        audit.write(actor, "TASK_ASSIGNEE", taskId, "TASK_ASSIGNEE_REMOVED", before, after);
    }

    private void validateContexts(Long matterId, Long patentId, Long protectionId, Authentication auth, String permission) {
        if (matterId == null && patentId == null && protectionId == null)
            throw new BadRequest("At least one task context is required.", "TASK_CONTEXT_REQUIRED");
        if (matterId != null) authorizer.requireMatter(auth, permission, matterId);
        if (patentId != null) {
            authorizer.requireResource(auth, permission, ResourceType.PATENT, patentId);
            if (jdbc.queryForObject("SELECT COUNT(*) FROM patent_record WHERE patent_id=?", Integer.class, patentId) == 0)
                throw new NotFound("Patent record", patentId);
        }
        if (protectionId != null) {
            authorizer.requireResource(auth, permission, ResourceType.PROTECTION_RECORD, protectionId);
            if (jdbc.queryForObject("SELECT COUNT(*) FROM protection_record WHERE protection_record_id=?", Integer.class, protectionId) == 0)
                throw new NotFound("Protection record", protectionId);
        }
    }

    private String accessSql(String alias, List<Object> args, long userId, String permission) {
        String sql = "((" + alias + ".matter_id IS NULL OR EXISTS (SELECT 1 FROM legal_matter mctx WHERE mctx.matter_id=" + alias +
                ".matter_id AND " + authorizer.matterAccessPredicate("mctx") + ")) AND (" + alias + ".patent_id IS NULL OR " +
                authorizer.resourceAccessPredicate(alias + ".patent_id", ResourceType.PATENT) + ") AND (" + alias +
                ".protection_record_id IS NULL OR " + authorizer.resourceAccessPredicate(alias + ".protection_record_id", ResourceType.PROTECTION_RECORD) + "))";
        authorizer.addMatterScopeArguments(args, userId, permission);
        authorizer.addResourceScopeArguments(args, userId, permission);
        authorizer.addResourceScopeArguments(args, userId, permission);
        return sql;
    }

    private TaskResponse find(long id) {
        return jdbc.query("SELECT " + COLUMNS + " FROM task t WHERE t.task_id=?", this::map, id)
                .stream().findFirst().orElseThrow(() -> new NotFound("Task", id));
    }
    private TaskResponse findForUpdate(long id) {
        return jdbc.query("SELECT " + COLUMNS + " FROM task t WHERE t.task_id=? FOR UPDATE", this::map, id)
                .stream().findFirst().orElseThrow(() -> new NotFound("Task", id));
    }
    private TaskResponse map(java.sql.ResultSet rs, int row) throws java.sql.SQLException {
        long id = rs.getLong("task_id");
        return new TaskResponse(id, (Long) rs.getObject("matter_id"), (Long) rs.getObject("patent_id"),
                (Long) rs.getObject("protection_record_id"), rs.getString("title"), rs.getString("description"),
                rs.getString("status"), rs.getString("priority"), rs.getLong("created_by_user_id"),
                instant(rs, "created_at"), instantNullable(rs, "completed_at"), assignees(id));
    }
    private List<TaskAssigneeResponse> assignees(long id) {
        return jdbc.query("SELECT ta.user_id,u.email,u.display_name,ta.assignment_status,ta.assigned_by_user_id,ta.assigned_at " +
                        "FROM task_assignee ta JOIN app_user u ON u.user_id=ta.user_id WHERE ta.task_id=? ORDER BY ta.assigned_at,ta.user_id",
                (rs, n) -> new TaskAssigneeResponse(rs.getLong(1), rs.getString(2), rs.getString(3), rs.getString(4),
                        (Long) rs.getObject(5), instant(rs, "assigned_at")), id);
    }
    private Map<String, Object> assigneeSnapshot(long taskId, long userId) {
        return jdbc.query("SELECT assignment_status,assigned_by_user_id,assigned_at FROM task_assignee WHERE task_id=? AND user_id=?",
                rs -> {
                    if (!rs.next()) return null;
                    Map<String, Object> snapshot = new LinkedHashMap<>();
                    snapshot.put("taskId", taskId); snapshot.put("userId", userId);
                    snapshot.put("status", rs.getString(1)); snapshot.put("assignedByUserId", (Long) rs.getObject(2));
                    snapshot.put("assignedAt", instant(rs, 3)); return snapshot;
                }, taskId, userId);
    }
    private static final String COLUMNS = "t.task_id,t.matter_id,t.patent_id,t.protection_record_id,t.title,t.description," +
            "t.status,t.priority,t.created_by_user_id,t.created_at,t.completed_at";
    private static Instant instant(java.sql.ResultSet rs, String column) throws java.sql.SQLException { return rs.getTimestamp(column, utc()).toInstant(); }
    private static Instant instant(java.sql.ResultSet rs, int column) throws java.sql.SQLException { return rs.getTimestamp(column, utc()).toInstant(); }
    private static Instant instantNullable(java.sql.ResultSet rs, String column) throws java.sql.SQLException {
        java.sql.Timestamp value = rs.getTimestamp(column, utc()); return value == null ? null : value.toInstant();
    }
    private static Calendar utc() { return Calendar.getInstance(TimeZone.getTimeZone("UTC")); }
    private static void nullableLong(PreparedStatement ps, int at, Long value) throws java.sql.SQLException {
        if (value == null) ps.setNull(at, java.sql.Types.BIGINT); else ps.setLong(at, value);
    }
    private void validatePriority(String priority) { validateEnum(priority, PRIORITIES, "INVALID_TASK_PRIORITY"); }
    private void validateEnum(String value, List<String> values, String code) {
        if (value == null || !values.contains(normalize(value))) throw new BadRequest("The requested value is not supported.", code);
    }
    private String normalize(String value) { return value == null ? null : value.trim().toUpperCase(Locale.ROOT); }
    private String clean(String value) { return value == null || value.isBlank() ? null : value.trim(); }
    private void validatePage(int page, int size) {
        if (page < 0 || size < 1 || size > 100) throw new BadRequest("Invalid pagination parameters.", "INVALID_PAGINATION");
    }
}
