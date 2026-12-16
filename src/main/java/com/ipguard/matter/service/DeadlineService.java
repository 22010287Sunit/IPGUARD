package com.ipguard.matter.service;

import com.ipguard.matter.api.DeadlineApiModels.*;
import com.ipguard.product.api.ProductApiModels.PageResponse;
import com.ipguard.product.service.AuditEventWriter;
import com.ipguard.product.service.GlobalPermissionAuthorizer;
import com.ipguard.product.service.GlobalPermissionAuthorizer.ResourceType;
import com.ipguard.product.service.ProductApiExceptions.BadRequest;
import com.ipguard.product.service.ProductApiExceptions.Conflict;
import com.ipguard.product.service.ProductApiExceptions.NotFound;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.sql.PreparedStatement;
import java.sql.Statement;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;

@Service
public class DeadlineService {
    private static final List<String> STATUSES = List.of("OPEN", "COMPLETED", "SUPERSEDED", "CANCELLED");
    private static final List<String> ORIGINS = List.of("INTERNAL", "EXTERNAL");
    private static final List<String> VERIFICATION = List.of("UNVERIFIED", "PENDING_REVIEW", "VERIFIED", "REJECTED");
    private final JdbcTemplate jdbc;
    private final GlobalPermissionAuthorizer authorizer;
    private final AuditEventWriter audit;

    public DeadlineService(JdbcTemplate jdbc, GlobalPermissionAuthorizer authorizer, AuditEventWriter audit) {
        this.jdbc = jdbc; this.authorizer = authorizer; this.audit = audit;
    }

    @Transactional
    public DeadlineResponse create(CreateDeadlineRequest request, Authentication authentication) {
        long actor = currentActor(authentication);
        validateContexts(request.taskId(), request.matterId(), request.patentId(), request.protectionRecordId(), authentication, "CREATE_EDIT");
        validateOrigin(request.origin());
        validateSource(request.sourceReferenceId());
        String verification = initialVerification(request.verificationState(), actor);
        long id = insert(request.taskId(), request.matterId(), request.patentId(), request.protectionRecordId(),
                request.deadlineKind().trim(), normalize(request.origin()), request.dueDate(), request.dueTime(),
                clean(request.timezone()), request.sourceReferenceId(), verification, actor, null, null);
        DeadlineResponse after = find(id);
        audit.write(actor, "DEADLINE", id, "DEADLINE_CREATED", null, after);
        return after;
    }

    @Transactional(readOnly = true)
    public PageResponse<DeadlineResponse> list(int page, int size, Long matterId, Long taskId, String status,
            String origin, LocalDate dueFrom, LocalDate dueTo, Authentication authentication) {
        validatePage(page, size);
        if (status != null) validateEnum(status, STATUSES, "INVALID_DEADLINE_STATUS");
        if (origin != null) validateOrigin(origin);
        if (dueFrom != null && dueTo != null && dueFrom.isAfter(dueTo))
            throw new BadRequest("dueFrom cannot be after dueTo.", "INVALID_DUE_DATE_RANGE");
        Long currentUser = authorizer.queryUserId(authentication);
        long userId = currentUser == null ? 0L : currentUser;
        List<Object> args = new ArrayList<>();
        StringBuilder where = new StringBuilder(" WHERE ").append(contextAccessSql("d", args, userId, "READ"));
        if (matterId != null) { where.append(" AND d.matter_id=?"); args.add(matterId); }
        if (taskId != null) { where.append(" AND d.task_id=?"); args.add(taskId); }
        if (status != null) { where.append(" AND d.status=?"); args.add(normalize(status)); }
        if (origin != null) { where.append(" AND d.origin=?"); args.add(normalize(origin)); }
        if (dueFrom != null) { where.append(" AND d.due_date>=?"); args.add(dueFrom); }
        if (dueTo != null) { where.append(" AND d.due_date<=?"); args.add(dueTo); }
        Long count = jdbc.queryForObject("SELECT COUNT(*) FROM deadline d" + where, Long.class, args.toArray());
        args.add(size); args.add((long) page * size);
        List<DeadlineResponse> content = jdbc.query("SELECT " + COLUMNS + " FROM deadline d" + where +
                " ORDER BY d.due_date,d.deadline_id LIMIT ? OFFSET ?", this::map, args.toArray());
        return new PageResponse<>(content, page, size, count == null ? 0 : count,
                (int) Math.ceil((count == null ? 0 : count) / (double) size));
    }

    @Transactional(readOnly = true)
    public DeadlineResponse get(long id, Authentication authentication) {
        authorizer.requireDeadline(authentication, "READ", id);
        return find(id);
    }

    /** Replacement insertion, old status change and both audit events commit or roll back together. */
    @Transactional
    public DeadlineResponse supersede(long id, SupersedeDeadlineRequest request, Authentication authentication) {
        long actor = authorizer.requireDeadline(authentication, "CREATE_EDIT", id);
        DeadlineResponse before = findForUpdate(id);
        if (!before.status().equals("OPEN"))
            throw new Conflict("Only an open deadline can be superseded.", "INVALID_DEADLINE_TRANSITION");
        if (jdbc.queryForObject("SELECT COUNT(*) FROM deadline WHERE superseded_deadline_id=?", Integer.class, id) > 0)
            throw new Conflict("This deadline already has a replacement.", "DEADLINE_ALREADY_SUPERSEDED");
        validateSource(request.sourceReferenceId());
        String verification = initialVerification(null, actor);
        long replacementId = insert(before.taskId(), before.matterId(), before.patentId(), before.protectionRecordId(),
                before.deadlineKind(), before.origin(), request.dueDate(), request.dueTime(), clean(request.timezone()),
                request.sourceReferenceId() == null ? before.sourceReferenceId() : request.sourceReferenceId(),
                verification, actor, id, request.reason().trim());
        jdbc.update("UPDATE deadline SET status='SUPERSEDED' WHERE deadline_id=?", id);
        DeadlineResponse oldAfter = find(id);
        DeadlineResponse replacement = find(replacementId);
        audit.write(actor, "DEADLINE", replacementId, "DEADLINE_REPLACEMENT_CREATED", null, replacement);
        audit.write(actor, "DEADLINE", id, "DEADLINE_SUPERSEDED", before, oldAfter);
        return replacement;
    }

    @Transactional
    public DeadlineResponse transition(long id, String requested, Authentication authentication) {
        long actor = authorizer.requireDeadline(authentication, "CREATE_EDIT", id);
        validateEnum(requested, STATUSES, "INVALID_DEADLINE_STATUS");
        String target = normalize(requested);
        if (!target.equals("COMPLETED") && !target.equals("CANCELLED"))
            throw new BadRequest("Deadlines may only be completed or cancelled through this endpoint.", "INVALID_DEADLINE_STATUS");
        DeadlineResponse before = findForUpdate(id);
        if (!before.status().equals("OPEN"))
            throw new Conflict("Only an open deadline can be completed or cancelled.", "INVALID_DEADLINE_TRANSITION");
        jdbc.update("UPDATE deadline SET status=? WHERE deadline_id=?", target, id);
        DeadlineResponse after = find(id);
        audit.write(actor, "DEADLINE", id, "DEADLINE_STATUS_CHANGED", before, after);
        return after;
    }

    @Transactional
    public DeadlineResponse verify(long id, VerifyDeadlineRequest request, Authentication authentication) {
        long actor = authorizer.requireDeadline(authentication, "VERIFY", id);
        validateEnum(request.verificationState(), List.of("VERIFIED", "REJECTED"), "INVALID_VERIFICATION_STATE");
        DeadlineResponse before = findForUpdate(id);
        if (!before.status().equals("OPEN"))
            throw new Conflict("Only an open deadline can be verified or rejected.", "INVALID_DEADLINE_TRANSITION");
        jdbc.update("UPDATE deadline SET verification_state=?,verified_by_user_id=?,reason=? WHERE deadline_id=?",
                normalize(request.verificationState()), actor, clean(request.reason()), id);
        DeadlineResponse after = find(id);
        audit.write(actor, "DEADLINE", id, "DEADLINE_VERIFICATION_CHANGED", before, after);
        return after;
    }

    private long insert(Long taskId, Long matterId, Long patentId, Long protectionId, String kind, String origin,
            LocalDate dueDate, LocalTime dueTime, String timezone, Long sourceId, String verification,
            long actor, Long supersededId, String reason) {
        GeneratedKeyHolder key = new GeneratedKeyHolder();
        jdbc.update(connection -> {
            PreparedStatement ps = connection.prepareStatement("INSERT INTO deadline " +
                    "(task_id,matter_id,patent_id,protection_record_id,deadline_kind,origin,due_date,due_time,timezone,status," +
                    "source_reference_id,verification_state,recorded_by_user_id,verified_by_user_id,superseded_deadline_id,reason) " +
                    "VALUES (?,?,?,?,?,?,?,?,?,'OPEN',?,?,?,NULL,?,?)", Statement.RETURN_GENERATED_KEYS);
            nullableLong(ps, 1, taskId); nullableLong(ps, 2, matterId); nullableLong(ps, 3, patentId); nullableLong(ps, 4, protectionId);
            ps.setString(5, kind); ps.setString(6, origin); ps.setObject(7, dueDate); ps.setObject(8, dueTime);
            ps.setString(9, timezone); nullableLong(ps, 10, sourceId); ps.setString(11, verification); ps.setLong(12, actor);
            nullableLong(ps, 13, supersededId); ps.setString(14, reason); return ps;
        }, key);
        return key.getKey().longValue();
    }

    private void validateContexts(Long taskId, Long matterId, Long patentId, Long protectionId,
                                  Authentication authentication, String permission) {
        if (taskId == null && matterId == null && patentId == null && protectionId == null)
            throw new BadRequest("At least one deadline context is required.", "DEADLINE_CONTEXT_REQUIRED");
        if (taskId != null) authorizer.requireTask(authentication, permission, taskId);
        if (matterId != null) authorizer.requireMatter(authentication, permission, matterId);
        if (patentId != null) {
            authorizer.requireResource(authentication, permission, ResourceType.PATENT, patentId);
            if (jdbc.queryForObject("SELECT COUNT(*) FROM patent_record WHERE patent_id=?", Integer.class, patentId) == 0)
                throw new NotFound("Patent record", patentId);
        }
        if (protectionId != null) {
            authorizer.requireResource(authentication, permission, ResourceType.PROTECTION_RECORD, protectionId);
            if (jdbc.queryForObject("SELECT COUNT(*) FROM protection_record WHERE protection_record_id=?", Integer.class, protectionId) == 0)
                throw new NotFound("Protection record", protectionId);
        }
    }

    private String contextAccessSql(String alias, List<Object> args, long userId, String permission) {
        String taskAlias = "tctx";
        String sql = "((" + alias + ".matter_id IS NULL OR EXISTS (SELECT 1 FROM legal_matter mctx WHERE mctx.matter_id=" + alias +
                ".matter_id AND " + authorizer.matterAccessPredicate("mctx") + ")) AND (" + alias + ".patent_id IS NULL OR " +
                authorizer.resourceAccessPredicate(alias + ".patent_id", ResourceType.PATENT) + ") AND (" + alias +
                ".protection_record_id IS NULL OR " + authorizer.resourceAccessPredicate(alias + ".protection_record_id", ResourceType.PROTECTION_RECORD) +
                ") AND (" + alias + ".task_id IS NULL OR EXISTS (SELECT 1 FROM task " + taskAlias + " WHERE " + taskAlias + ".task_id=" +
                alias + ".task_id AND " + taskAccessSql(taskAlias) + ")))";
        appendContextArgs(args, userId, permission);
        appendContextArgs(args, userId, permission);
        return sql;
    }
    private String taskAccessSql(String alias) {
        return "((" + alias + ".matter_id IS NULL OR EXISTS (SELECT 1 FROM legal_matter tm WHERE tm.matter_id=" + alias +
                ".matter_id AND " + authorizer.matterAccessPredicate("tm") + ")) AND (" + alias + ".patent_id IS NULL OR " +
                authorizer.resourceAccessPredicate(alias + ".patent_id", ResourceType.PATENT) + ") AND (" + alias +
                ".protection_record_id IS NULL OR " + authorizer.resourceAccessPredicate(alias + ".protection_record_id", ResourceType.PROTECTION_RECORD) + "))";
    }
    private void appendContextArgs(List<Object> args, long userId, String permission) {
        authorizer.addMatterScopeArguments(args, userId, permission);
        authorizer.addResourceScopeArguments(args, userId, permission);
        authorizer.addResourceScopeArguments(args, userId, permission);
    }

    private DeadlineResponse find(long id) {
        return jdbc.query("SELECT " + COLUMNS + " FROM deadline d WHERE d.deadline_id=?", this::map, id)
                .stream().findFirst().orElseThrow(() -> new NotFound("Deadline", id));
    }
    private DeadlineResponse findForUpdate(long id) {
        return jdbc.query("SELECT " + COLUMNS + " FROM deadline d WHERE d.deadline_id=? FOR UPDATE", this::map, id)
                .stream().findFirst().orElseThrow(() -> new NotFound("Deadline", id));
    }
    private DeadlineResponse map(java.sql.ResultSet rs, int row) throws java.sql.SQLException {
        return new DeadlineResponse(rs.getLong("deadline_id"), (Long) rs.getObject("task_id"),
                (Long) rs.getObject("matter_id"), (Long) rs.getObject("patent_id"),
                (Long) rs.getObject("protection_record_id"), rs.getString("deadline_kind"), rs.getString("origin"),
                rs.getObject("due_date", LocalDate.class), rs.getObject("due_time", LocalTime.class),
                rs.getString("timezone"), rs.getString("status"), (Long) rs.getObject("source_reference_id"),
                rs.getString("verification_state"), rs.getLong("recorded_by_user_id"),
                (Long) rs.getObject("verified_by_user_id"), (Long) rs.getObject("superseded_deadline_id"),
                rs.getString("reason"), instant(rs, "created_at"), instant(rs, "updated_at"));
    }
    private static final String COLUMNS = "d.deadline_id,d.task_id,d.matter_id,d.patent_id,d.protection_record_id," +
            "d.deadline_kind,d.origin,d.due_date,d.due_time,d.timezone,d.status,d.source_reference_id,d.verification_state," +
            "d.recorded_by_user_id,d.verified_by_user_id,d.superseded_deadline_id,d.reason,d.created_at,d.updated_at";
    private String initialVerification(String requested, long actor) {
        boolean analyst = jdbc.queryForObject("SELECT EXISTS(SELECT 1 FROM user_role_assignment a JOIN role r ON r.role_id=a.role_id " +
                "WHERE a.user_id=? AND r.role_key='IP_ANALYST' AND (a.expires_at IS NULL OR a.expires_at>UTC_TIMESTAMP(6)))",
                Boolean.class, actor);
        String state = requested == null || requested.isBlank() ? (analyst ? "PENDING_REVIEW" : "UNVERIFIED") : normalize(requested);
        if (!VERIFICATION.contains(state))
            throw new BadRequest("The requested verification state is not supported.", "INVALID_VERIFICATION_STATE");
        if (analyst && !state.equals("PENDING_REVIEW"))
            throw new BadRequest("IP_ANALYST users may submit deadlines only as PENDING_REVIEW.", "ANALYST_PENDING_REVIEW_REQUIRED");
        if (!VERIFICATION.subList(0, 2).contains(state))
            throw new BadRequest("New deadlines must start as UNVERIFIED or PENDING_REVIEW.", "INVALID_VERIFICATION_STATE");
        return state;
    }
    private long currentActor(Authentication authentication) {
        Long userId = authorizer.queryUserId(authentication);
        if (userId == null) return authorizer.requireGlobal(authentication, "CREATE_EDIT");
        return userId;
    }
    private void validateSource(Long sourceId) {
        if (sourceId != null && jdbc.queryForObject("SELECT COUNT(*) FROM source_reference WHERE source_reference_id=?", Integer.class, sourceId) == 0)
            throw new NotFound("Source reference", sourceId);
    }
    private void validateOrigin(String origin) { validateEnum(origin, ORIGINS, "INVALID_DEADLINE_ORIGIN"); }
    private void validateEnum(String value, List<String> allowed, String code) {
        if (value == null || !allowed.contains(normalize(value))) throw new BadRequest("The requested value is not supported.", code);
    }
    private String normalize(String value) { return value == null ? null : value.trim().toUpperCase(Locale.ROOT); }
    private String clean(String value) { return value == null || value.isBlank() ? null : value.trim(); }
    private static Instant instant(java.sql.ResultSet rs, String column) throws java.sql.SQLException { return rs.getTimestamp(column, utc()).toInstant(); }
    private static Calendar utc() { return Calendar.getInstance(TimeZone.getTimeZone("UTC")); }
    private static void nullableLong(PreparedStatement ps, int at, Long value) throws java.sql.SQLException {
        if (value == null) ps.setNull(at, java.sql.Types.BIGINT); else ps.setLong(at, value);
    }
    private void validatePage(int page, int size) {
        if (page < 0 || size < 1 || size > 100) throw new BadRequest("Invalid pagination parameters.", "INVALID_PAGINATION");
    }
}
