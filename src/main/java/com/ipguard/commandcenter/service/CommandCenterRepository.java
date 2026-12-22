package com.ipguard.commandcenter.service;

import com.ipguard.commandcenter.api.CommandCenterApiModels.LinkedRecord;
import com.ipguard.commandcenter.api.CommandCenterApiModels.QueueOwner;
import com.ipguard.commandcenter.api.CommandCenterApiModels.QueueRow;
import com.ipguard.product.service.GlobalPermissionAuthorizer;
import com.ipguard.product.service.GlobalPermissionAuthorizer.ResourceType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Repository
public class CommandCenterRepository {
    private static final String VERIFICATION_REASON_SQL = "CASE " +
            "WHEN o.verification_state='UNVERIFIED' THEN 'UNVERIFIED' " +
            "WHEN o.verification_state='PENDING_REVIEW' THEN 'PENDING_REVIEW' " +
            "WHEN o.verification_state='VERIFIED' AND o.verified_at IS NOT NULL " +
            "AND DATE(CONVERT_TZ(o.verified_at, @@session.time_zone, '+00:00')) < ? " +
            "THEN 'STALE_VERIFICATION' ELSE NULL END";

    private final JdbcTemplate jdbc;
    private final GlobalPermissionAuthorizer authorizer;

    public CommandCenterRepository(JdbcTemplate jdbc, GlobalPermissionAuthorizer authorizer) {
        this.jdbc = jdbc;
        this.authorizer = authorizer;
    }

    public List<QueueRow> verificationRows(long userId, LocalDate utcToday, int stalenessDays,
            String reason, Long matterId, String matterNumber, String recordType, int page, int size) {
        Query query = verificationQuery(userId, utcToday, stalenessDays, reason, matterId, matterNumber, recordType);
        List<Object> arguments = new ArrayList<>(query.arguments());
        arguments.add(size);
        arguments.add((long) page * size);
        return jdbc.query("SELECT q.* FROM " + query.fromWhere() +
                        " ORDER BY CASE q.reason WHEN 'STALE_VERIFICATION' THEN 2 ELSE 1 END DESC," +
                        " q.age_base_date ASC, q.record_id ASC, q.record_type ASC LIMIT ? OFFSET ?",
                (rs, row) -> {
                    String type = rs.getString("record_type");
                    long resourceId = rs.getLong("resource_id");
                    String sourcePath = switch (type) {
                        case "PATENT_STATUS_OBSERVATION" -> "/api/patents/" + resourceId + "/status-observations";
                        case "PATENT_TERM_OBSERVATION" -> "/api/patents/" + resourceId + "/term-observations";
                        case "PROTECTION_OBSERVATION" -> "/api/protection-records/" + resourceId + "/observations";
                        default -> throw new IllegalStateException("Unexpected verification record type: " + type);
                    };
                    LocalDate verifiedDate = rs.getObject("age_base_date", LocalDate.class);
                    Long ageDays = "STALE_VERIFICATION".equals(rs.getString("reason")) && verifiedDate != null
                            ? ChronoUnit.DAYS.between(verifiedDate, utcToday) : null;
                    return new QueueRow(rs.getString("reason"), severity(rs.getString("reason")),
                            new LinkedRecord(type, rs.getLong("record_id"), rs.getString("record_label")),
                            new QueueOwner(rs.getLong("owner_id"), rs.getString("owner_name")),
                            null, ageDays, nextAction(rs.getString("reason")), sourcePath);
                }, arguments.toArray());
    }

    public long verificationCount(long userId, LocalDate utcToday, int stalenessDays,
            String reason, Long matterId, String matterNumber, String recordType) {
        Query query = verificationQuery(userId, utcToday, stalenessDays, reason, matterId, matterNumber, recordType);
        Long count = jdbc.queryForObject("SELECT COUNT(*) FROM " + query.fromWhere(),
                Long.class, query.arguments().toArray());
        return count == null ? 0 : count;
    }

    public Map<String, Long> verificationCountsByReason(long userId, LocalDate utcToday, int stalenessDays,
            String reason, Long matterId, String matterNumber, String recordType) {
        Query query = verificationQuery(userId, utcToday, stalenessDays, reason, matterId, matterNumber, recordType);
        Map<String, Long> counts = new LinkedHashMap<>();
        jdbc.query("SELECT q.reason, COUNT(*) AS row_count FROM " + query.fromWhere() +
                        " GROUP BY q.reason ORDER BY q.reason",
                rs -> { counts.put(rs.getString("reason"), rs.getLong("row_count")); },
                query.arguments().toArray());
        return counts;
    }

    public long verificationProtectionCount(long userId, LocalDate utcToday, int stalenessDays,
            String reason, Long matterId, String matterNumber, String recordType) {
        Query query = verificationQuery(userId, utcToday, stalenessDays, reason, matterId, matterNumber, recordType);
        Long count = jdbc.queryForObject("SELECT COUNT(*) FROM " + query.fromWhere() +
                " AND q.record_type='PROTECTION_OBSERVATION'", Long.class, query.arguments().toArray());
        return count == null ? 0 : count;
    }

    public List<QueueRow> deadlineRows(long userId, LocalDate utcToday, LocalDate warningEndDate,
            String reason, Long matterId, String matterNumber, LocalDate dueDateFrom, LocalDate dueDateTo,
            int page, int size) {
        Query query = deadlineQuery(userId, utcToday, warningEndDate, reason, matterId, matterNumber, dueDateFrom, dueDateTo);
        List<Object> arguments = new ArrayList<>(query.arguments());
        arguments.add(size);
        arguments.add((long) page * size);
        return jdbc.query("SELECT q.* FROM " + query.fromWhere() +
                        " ORDER BY CASE q.reason WHEN 'OVERDUE' THEN 2 ELSE 1 END DESC," +
                        " q.due_date ASC, q.record_id ASC LIMIT ? OFFSET ?",
                (rs, row) -> {
                    String reasonCode = rs.getString("reason");
                    long id = rs.getLong("record_id");
                    return new QueueRow(reasonCode, deadlineSeverity(reasonCode),
                            new LinkedRecord("DEADLINE", id, rs.getString("record_label")),
                            new QueueOwner(rs.getLong("owner_id"), rs.getString("owner_name")),
                            rs.getObject("due_date", LocalDate.class), null,
                            deadlineNextAction(reasonCode), "/api/deadlines/" + id);
                }, arguments.toArray());
    }

    public long deadlineCount(long userId, LocalDate utcToday, LocalDate warningEndDate,
            String reason, Long matterId, String matterNumber, LocalDate dueDateFrom, LocalDate dueDateTo) {
        Query query = deadlineQuery(userId, utcToday, warningEndDate, reason, matterId, matterNumber, dueDateFrom, dueDateTo);
        Long count = jdbc.queryForObject("SELECT COUNT(*) FROM " + query.fromWhere(),
                Long.class, query.arguments().toArray());
        return count == null ? 0 : count;
    }

    public Map<String, Long> deadlineCountsByReason(long userId, LocalDate utcToday, LocalDate warningEndDate,
            String reason, Long matterId, String matterNumber, LocalDate dueDateFrom, LocalDate dueDateTo) {
        Query query = deadlineQuery(userId, utcToday, warningEndDate, reason, matterId, matterNumber, dueDateFrom, dueDateTo);
        Map<String, Long> counts = new LinkedHashMap<>();
        jdbc.query("SELECT q.reason, COUNT(*) AS row_count FROM " + query.fromWhere() +
                        " GROUP BY q.reason ORDER BY q.reason",
                rs -> { counts.put(rs.getString("reason"), rs.getLong("row_count")); },
                query.arguments().toArray());
        return counts;
    }

    public List<QueueRow> unassignedTaskRows(long userId, String reason, Long matterId, String matterNumber,
            int page, int size) {
        Query query = unassignedTaskQuery(userId, reason, matterId, matterNumber);
        List<Object> arguments = new ArrayList<>(query.arguments());
        arguments.add(size);
        arguments.add((long) page * size);
        return jdbc.query("SELECT q.* FROM " + query.fromWhere() +
                        " ORDER BY CASE q.priority WHEN 'HIGH' THEN 3 WHEN 'MEDIUM' THEN 2 ELSE 1 END DESC," +
                        " q.record_id ASC LIMIT ? OFFSET ?",
                (rs, row) -> {
                    long id = rs.getLong("record_id");
                    return new QueueRow(rs.getString("reason"), "LOW",
                            new LinkedRecord("TASK", id, rs.getString("record_label")),
                            new QueueOwner(rs.getLong("owner_id"), rs.getString("owner_name")),
                            null, null, "Assign an owner to this task.", "/api/tasks/" + id);
                }, arguments.toArray());
    }

    public long unassignedTaskCount(long userId, String reason, Long matterId, String matterNumber) {
        Query query = unassignedTaskQuery(userId, reason, matterId, matterNumber);
        Long count = jdbc.queryForObject("SELECT COUNT(*) FROM " + query.fromWhere(),
                Long.class, query.arguments().toArray());
        return count == null ? 0 : count;
    }

    public Map<String, Long> unassignedTaskCountsByReason(long userId, String reason, Long matterId, String matterNumber) {
        Query query = unassignedTaskQuery(userId, reason, matterId, matterNumber);
        Map<String, Long> counts = new LinkedHashMap<>();
        jdbc.query("SELECT q.reason, COUNT(*) AS row_count FROM " + query.fromWhere() +
                        " GROUP BY q.reason ORDER BY q.reason",
                rs -> { counts.put(rs.getString("reason"), rs.getLong("row_count")); },
                query.arguments().toArray());
        return counts;
    }

    private Query verificationQuery(long userId, LocalDate utcToday, int stalenessDays,
            String reason, Long matterId, String matterNumber, String recordType) {
        LocalDate staleBeforeDate = utcToday.minusDays(stalenessDays);
        String status = verificationBranch("PATENT_STATUS_OBSERVATION", "patent_status_observation",
                "status_observation_id", "patent_id", "CONCAT(pat.identifier_display, ' status')",
                "JOIN patent_record pat ON pat.patent_id=o.patent_id",
                authorizer.resourceAccessPredicate("pat.patent_id", ResourceType.PATENT));
        String term = verificationBranch("PATENT_TERM_OBSERVATION", "patent_term_observation",
                "patent_term_observation_id", "patent_id", "CONCAT(pat.identifier_display, ' ', o.date_kind)",
                "JOIN patent_record pat ON pat.patent_id=o.patent_id",
                authorizer.resourceAccessPredicate("pat.patent_id", ResourceType.PATENT));
        String protection = protectionVerificationBranch();
        StringBuilder fromWhere = new StringBuilder("(").append(status).append(" UNION ALL ")
                .append(term).append(" UNION ALL ").append(protection).append(") q WHERE q.reason IS NOT NULL");
        List<Object> arguments = new ArrayList<>();
        arguments.add(staleBeforeDate);
        addReadScope(arguments, userId);
        arguments.add(staleBeforeDate);
        addReadScope(arguments, userId);
        arguments.add(staleBeforeDate);
        addReadScope(arguments, userId);
        if (reason != null) {
            fromWhere.append(" AND q.reason=?");
            arguments.add(reason);
        }
        if (recordType != null) {
            fromWhere.append(" AND q.record_type=?");
            arguments.add(recordType);
        }
        if (matterId != null) {
            fromWhere.append(" AND EXISTS (SELECT 1 FROM legal_matter fm WHERE fm.matter_id=? AND ")
                    .append(authorizer.matterAccessPredicate("fm")).append(") AND ")
                    .append("((q.record_type IN ('PATENT_STATUS_OBSERVATION','PATENT_TERM_OBSERVATION') " +
                    "AND EXISTS (SELECT 1 FROM matter_patent mp WHERE mp.matter_id=? AND mp.patent_id=q.resource_id)) " +
                    "OR (q.record_type='PROTECTION_OBSERVATION' AND EXISTS (SELECT 1 FROM matter_protection mp " +
                    "WHERE mp.matter_id=? AND mp.protection_record_id=q.resource_id)))");
            arguments.add(matterId);
            authorizer.addMatterScopeArguments(arguments, userId, "READ");
            arguments.add(matterId);
            arguments.add(matterId);
        }
        if (matterNumber != null && !matterNumber.isEmpty()) {
            fromWhere.append(" AND EXISTS (SELECT 1 FROM legal_matter fm WHERE fm.matter_number=? AND ")
                    .append(matterId == null ? "" : "fm.matter_id=? AND ")
                    .append(authorizer.matterAccessPredicate("fm")).append(" AND ")
                    .append("((q.record_type IN ('PATENT_STATUS_OBSERVATION','PATENT_TERM_OBSERVATION') " +
                            "AND EXISTS (SELECT 1 FROM matter_patent mp WHERE mp.matter_id=fm.matter_id " +
                            "AND mp.patent_id=q.resource_id)) " +
                            "OR (q.record_type='PROTECTION_OBSERVATION' AND EXISTS " +
                            "(SELECT 1 FROM matter_protection mp WHERE mp.matter_id=fm.matter_id " +
                            "AND mp.protection_record_id=q.resource_id))))");
            arguments.add(matterNumber);
            if (matterId != null) arguments.add(matterId);
            authorizer.addMatterScopeArguments(arguments, userId, "READ");
        }
        return new Query(fromWhere.toString(), arguments);
    }

    private Query deadlineQuery(long userId, LocalDate utcToday, LocalDate warningEndDate,
            String reason, Long matterId, String matterNumber, LocalDate dueDateFrom, LocalDate dueDateTo) {
        List<Object> scopeArguments = new ArrayList<>();
        String contextScope = deadlineContextAccessSql("d", scopeArguments, userId);
        StringBuilder fromWhere = new StringBuilder("(SELECT CASE WHEN d.due_date < ? THEN 'OVERDUE' ")
                .append("WHEN d.due_date >= ? AND d.due_date <= ? THEN 'APPROACHING' ELSE NULL END AS reason, ")
                .append("'DEADLINE' AS record_type, d.deadline_id AS record_id, d.deadline_id AS resource_id, ")
                .append("d.deadline_kind AS record_label, u.user_id AS owner_id, u.display_name AS owner_name, ")
                .append("d.due_date AS due_date, d.matter_id AS matter_id, d.task_id AS task_id, ")
                .append("NULL AS age_base_date FROM deadline d JOIN app_user u ON u.user_id=d.recorded_by_user_id ")
                .append("WHERE d.status='OPEN' AND ").append(contextScope).append(") q WHERE q.reason IS NOT NULL");
        List<Object> arguments = new ArrayList<>();
        arguments.add(utcToday);
        arguments.add(utcToday);
        arguments.add(warningEndDate);
        arguments.addAll(scopeArguments);
        if (reason != null) {
            fromWhere.append(" AND q.reason=?");
            arguments.add(reason);
        }
        if (matterId != null) {
            fromWhere.append(" AND (q.matter_id=? OR EXISTS (SELECT 1 FROM task linked_task " +
                    "WHERE linked_task.task_id=q.task_id AND linked_task.matter_id=?))");
            arguments.add(matterId);
            arguments.add(matterId);
        }
        if (matterNumber != null && !matterNumber.isEmpty()) {
            fromWhere.append(" AND EXISTS (SELECT 1 FROM legal_matter fm WHERE fm.matter_number=? AND ")
                    .append(matterId == null ? "" : "fm.matter_id=? AND ")
                    .append(authorizer.matterAccessPredicate("fm"))
                    .append(" AND (q.matter_id=fm.matter_id OR EXISTS (SELECT 1 FROM task linked_task " +
                            "WHERE linked_task.task_id=q.task_id AND linked_task.matter_id=fm.matter_id)))");
            arguments.add(matterNumber);
            if (matterId != null) arguments.add(matterId);
            authorizer.addMatterScopeArguments(arguments, userId, "READ");
        }
        if (dueDateFrom != null) {
            fromWhere.append(" AND q.due_date>=?");
            arguments.add(dueDateFrom);
        }
        if (dueDateTo != null) {
            fromWhere.append(" AND q.due_date<=?");
            arguments.add(dueDateTo);
        }
        return new Query(fromWhere.toString(), arguments);
    }

    private Query unassignedTaskQuery(long userId, String reason, Long matterId, String matterNumber) {
        List<Object> scopeArguments = new ArrayList<>();
        String taskScope = taskContextAccessSql("t");
        appendTaskContextArguments(scopeArguments, userId);
        StringBuilder fromWhere = new StringBuilder("(SELECT 'UNASSIGNED' AS reason, 'TASK' AS record_type, ")
                .append("t.task_id AS record_id, t.task_id AS resource_id, t.title AS record_label, ")
                .append("creator.user_id AS owner_id, creator.display_name AS owner_name, t.priority AS priority, ")
                .append("t.status AS status, t.matter_id AS matter_id, NULL AS due_date, NULL AS age_base_date FROM task t ")
                .append("JOIN app_user creator ON creator.user_id=t.created_by_user_id WHERE ")
                .append("t.status IN ('OPEN','IN_PROGRESS','BLOCKED') AND NOT EXISTS ")
                .append("(SELECT 1 FROM task_assignee ta WHERE ta.task_id=t.task_id AND ta.assignment_status='ACTIVE') ")
                .append("AND ").append(taskScope).append(") q WHERE 1=1");
        List<Object> arguments = new ArrayList<>(scopeArguments);
        if (reason != null) {
            fromWhere.append(" AND q.reason=?");
            arguments.add(reason);
        }
        if (matterId != null) {
            fromWhere.append(" AND q.matter_id=?");
            arguments.add(matterId);
        }
        if (matterNumber != null && !matterNumber.isEmpty()) {
            fromWhere.append(" AND EXISTS (SELECT 1 FROM legal_matter fm WHERE fm.matter_id=q.matter_id " +
                    "AND fm.matter_number=? AND ").append(authorizer.matterAccessPredicate("fm")).append(")");
            arguments.add(matterNumber);
            authorizer.addMatterScopeArguments(arguments, userId, "READ");
        }
        return new Query(fromWhere.toString(), arguments);
    }

    private String deadlineContextAccessSql(String alias, List<Object> arguments, long userId) {
        String taskAlias = "cc_task_context";
        String contextPredicate = "((" + alias + ".matter_id IS NULL OR EXISTS (SELECT 1 FROM legal_matter mctx " +
                "WHERE mctx.matter_id=" + alias + ".matter_id AND " + authorizer.matterAccessPredicate("mctx") +
                ")) AND (" + alias + ".patent_id IS NULL OR " +
                authorizer.resourceAccessPredicate(alias + ".patent_id", ResourceType.PATENT) +
                ") AND (" + alias + ".protection_record_id IS NULL OR " +
                authorizer.resourceAccessPredicate(alias + ".protection_record_id", ResourceType.PROTECTION_RECORD) +
                ") AND (" + alias + ".task_id IS NULL OR EXISTS (SELECT 1 FROM task " + taskAlias +
                " WHERE " + taskAlias + ".task_id=" + alias + ".task_id AND " + taskContextAccessSql(taskAlias) + ")))";
        appendTaskContextArguments(arguments, userId);
        appendTaskContextArguments(arguments, userId);
        return contextPredicate;
    }

    private String taskContextAccessSql(String alias) {
        return "((" + alias + ".matter_id IS NULL OR EXISTS (SELECT 1 FROM legal_matter tmctx " +
                "WHERE tmctx.matter_id=" + alias + ".matter_id AND " + authorizer.matterAccessPredicate("tmctx") +
                ")) AND (" + alias + ".patent_id IS NULL OR " +
                authorizer.resourceAccessPredicate(alias + ".patent_id", ResourceType.PATENT) +
                ") AND (" + alias + ".protection_record_id IS NULL OR " +
                authorizer.resourceAccessPredicate(alias + ".protection_record_id", ResourceType.PROTECTION_RECORD) + "))";
    }

    private void appendTaskContextArguments(List<Object> arguments, long userId) {
        authorizer.addMatterScopeArguments(arguments, userId, "READ");
        authorizer.addResourceScopeArguments(arguments, userId, "READ");
        authorizer.addResourceScopeArguments(arguments, userId, "READ");
    }

    private String verificationBranch(String recordType, String table, String observationIdColumn,
            String resourceIdColumn, String label, String resourceJoin, String scopePredicate) {
        return "SELECT " + VERIFICATION_REASON_SQL + " AS reason, '" + recordType + "' AS record_type, " +
                "o." + observationIdColumn + " AS record_id, o." + resourceIdColumn +
                " AS resource_id, " + label + " AS record_label, u.user_id AS owner_id, " +
                "u.display_name AS owner_name, DATE(CONVERT_TZ(o.verified_at, @@session.time_zone, '+00:00')) " +
                "AS age_base_date FROM " + table + " o " + resourceJoin +
                " JOIN app_user u ON u.user_id=o.recorded_by_user_id WHERE " + scopePredicate +
                " AND NOT EXISTS (SELECT 1 FROM " + table + " newer WHERE newer.supersedes_observation_id=" +
                "o." + observationIdColumn + ")";
    }

    private String protectionVerificationBranch() {
        String label = "CONCAT(pt.label, ': ', COALESCE(NULLIF(prot.title,''), NULLIF(prot.external_identifier,''), " +
                "CONCAT('record ',prot.protection_record_id)))";
        return verificationBranch("PROTECTION_OBSERVATION", "protection_observation",
                "protection_observation_id", "protection_record_id", label,
                "JOIN protection_record prot ON prot.protection_record_id=o.protection_record_id " +
                        "JOIN protection_type pt ON pt.protection_type_id=prot.protection_type_id",
                authorizer.resourceAccessPredicate("prot.protection_record_id", ResourceType.PROTECTION_RECORD));
    }

    private void addReadScope(List<Object> arguments, long userId) {
        authorizer.addResourceScopeArguments(arguments, userId, "READ");
    }

    private String severity(String reason) {
        return switch (reason) {
            case "STALE_VERIFICATION" -> "MEDIUM";
            case "UNVERIFIED", "PENDING_REVIEW" -> "LOW";
            default -> throw new IllegalStateException("Unexpected verification queue reason: " + reason);
        };
    }

    private String nextAction(String reason) {
        return switch (reason) {
            case "UNVERIFIED" -> "Verify the observation against its source.";
            case "PENDING_REVIEW" -> "Review the submitted observation.";
            case "STALE_VERIFICATION" -> "Reconfirm the observation against current sources.";
            default -> throw new IllegalStateException("Unexpected verification queue reason: " + reason);
        };
    }

    private String deadlineSeverity(String reason) {
        return switch (reason) {
            case "OVERDUE" -> "HIGH";
            case "APPROACHING" -> "MEDIUM";
            default -> throw new IllegalStateException("Unexpected deadline queue reason: " + reason);
        };
    }

    private String deadlineNextAction(String reason) {
        return switch (reason) {
            case "OVERDUE" -> "Review and update this overdue deadline.";
            case "APPROACHING" -> "Review the upcoming deadline and confirm next steps.";
            default -> throw new IllegalStateException("Unexpected deadline queue reason: " + reason);
        };
    }

    private record Query(String fromWhere, List<Object> arguments) { }
}
