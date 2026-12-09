package com.ipguard.patent.service;

import com.ipguard.patent.api.PatentFamilyModels.AddFamilyMemberRequest;
import com.ipguard.patent.api.PatentFamilyModels.CreateFamilyRequest;
import com.ipguard.patent.api.PatentFamilyModels.FamilyMembershipResponse;
import com.ipguard.patent.api.PatentFamilyModels.PatentFamilyResponse;
import com.ipguard.patent.api.PatentFamilyModels.UpdateFamilyMemberRequest;
import com.ipguard.product.service.AuditEventWriter;
import com.ipguard.product.service.GlobalPermissionAuthorizer;
import com.ipguard.product.service.GlobalPermissionAuthorizer.ResourceType;
import com.ipguard.product.service.ProductApiExceptions.Conflict;
import com.ipguard.product.service.ProductApiExceptions.NotFound;
import com.ipguard.product.service.ProductApiExceptions.Forbidden;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.sql.PreparedStatement;
import java.sql.Statement;
import java.time.Instant;
import java.util.List;

@Service
public class PatentFamilyService {
    private final JdbcTemplate jdbc;
    private final GlobalPermissionAuthorizer authorizer;
    private final AuditEventWriter audit;

    public PatentFamilyService(JdbcTemplate jdbc, GlobalPermissionAuthorizer authorizer, AuditEventWriter audit) {
        this.jdbc = jdbc;
        this.authorizer = authorizer;
        this.audit = audit;
    }

    @Transactional
    public PatentFamilyResponse create(CreateFamilyRequest request, Authentication authentication) {
        long actor = authorizer.requireGlobal(authentication, "CREATE_EDIT");
        GeneratedKeyHolder key = new GeneratedKeyHolder();
        jdbc.update(connection -> {
            PreparedStatement statement = connection.prepareStatement(
                    "INSERT INTO patent_family(name,description,created_by_user_id) VALUES (?,?,?)",
                    Statement.RETURN_GENERATED_KEYS);
            statement.setString(1, request.name().trim());
            statement.setString(2, clean(request.description()));
            statement.setLong(3, actor);
            return statement;
        }, key);
        long familyId = key.getKey().longValue();
        PatentFamilyResponse response = family(familyId);
        audit.write(actor, "PATENT_FAMILY", familyId, "PATENT_FAMILY_CREATED", null, response);
        return response;
    }

    @Transactional(readOnly = true)
    public List<PatentFamilyResponse> list(Authentication authentication) {
        var scope = authorizer.readScope(authentication);
        String sql = "SELECT DISTINCT f.patent_family_id,f.name,f.description,f.created_by_user_id,f.created_at " +
                "FROM patent_family f LEFT JOIN patent_family_member m ON m.family_id=f.patent_family_id " +
                "LEFT JOIN portfolio_patent pp ON pp.patent_id=m.patent_id " +
                "LEFT JOIN user_role_assignment a ON a.portfolio_id=pp.portfolio_id AND a.user_id=? AND a.scope_type='PORTFOLIO' " +
                "LEFT JOIN role_permission rp ON rp.role_id=a.role_id LEFT JOIN permission pm ON pm.permission_id=rp.permission_id " +
                "WHERE ?=TRUE OR (a.assignment_id IS NOT NULL AND (a.expires_at IS NULL OR a.expires_at>UTC_TIMESTAMP(6)) AND pm.permission_key='READ') " +
                "ORDER BY f.name,f.patent_family_id";
        return jdbc.query(sql, (rs, row) -> new PatentFamilyResponse(rs.getLong(1), rs.getString(2),
                rs.getString(3), rs.getLong(4), rs.getTimestamp(5).toInstant()), scope.userId(), scope.global());
    }

    @Transactional(readOnly = true)
    public PatentFamilyResponse get(long familyId, Authentication authentication) {
        requireReadableFamily(familyId, authentication);
        return family(familyId);
    }

    @Transactional(readOnly = true)
    public List<FamilyMembershipResponse> members(long familyId, Authentication authentication) {
        requireReadableFamily(familyId, authentication);
        var scope = authorizer.readScope(authentication);
        String sql = "SELECT DISTINCT m.family_id,m.patent_id,m.membership_basis,m.review_state,m.source_reference_id,m.added_by_user_id,m.added_at " +
                "FROM patent_family_member m LEFT JOIN portfolio_patent pp ON pp.patent_id=m.patent_id " +
                "LEFT JOIN user_role_assignment a ON a.portfolio_id=pp.portfolio_id AND a.user_id=? AND a.scope_type='PORTFOLIO' " +
                "LEFT JOIN role_permission rp ON rp.role_id=a.role_id LEFT JOIN permission pm ON pm.permission_id=rp.permission_id " +
                "WHERE m.family_id=? AND (?=TRUE OR (a.assignment_id IS NOT NULL AND (a.expires_at IS NULL OR a.expires_at>UTC_TIMESTAMP(6)) AND pm.permission_key='READ')) " +
                "ORDER BY m.patent_id";
        return jdbc.query(sql, (rs, row) -> new FamilyMembershipResponse(rs.getLong(1), rs.getLong(2),
                rs.getString(3), rs.getString(4), rs.getObject(5, Long.class), rs.getLong(6),
                rs.getTimestamp(7).toInstant(), null, null), scope.userId(), familyId, scope.global());
    }

    @Transactional
    public FamilyMembershipResponse updateMember(long familyId, long patentId, UpdateFamilyMemberRequest request,
                                                   Authentication authentication) {
        requireReadableFamily(familyId, authentication);
        long actor = authorizer.requireResource(authentication, "CREATE_EDIT", ResourceType.PATENT, patentId);
        FamilyMembershipResponse before = membershipForUpdate(familyId, patentId);
        if (request.sourceReferenceId() != null) requireExists("source_reference", "source_reference_id", request.sourceReferenceId(), "Source reference");
        jdbc.update("UPDATE patent_family_member SET membership_basis=?,source_reference_id=? WHERE family_id=? AND patent_id=?",
                request.membershipBasis().trim(), request.sourceReferenceId(), familyId, patentId);
        FamilyMembershipResponse after = membership(familyId, patentId, null, null);
        audit.write(actor, "PATENT_FAMILY_MEMBER", familyId, "PATENT_FAMILY_MEMBER_UPDATED", before, after);
        return after;
    }

    @Transactional
    public FamilyMembershipResponse addMember(long familyId, AddFamilyMemberRequest request,
                                              Authentication authentication) {
        long actor = authorizer.requireResource(authentication, "CREATE_EDIT", ResourceType.PATENT,
                request.patentId());
        requireExists("patent_family", "patent_family_id", familyId, "Patent family");
        requireFamilyPatentScope(familyId, request.patentId(), authentication, "CREATE_EDIT");
        requireExists("patent_record", "patent_id", request.patentId(), "Patent record");
        if (request.sourceReferenceId() != null) {
            requireExists("source_reference", "source_reference_id", request.sourceReferenceId(), "Source reference");
        }
        jdbc.update("INSERT INTO patent_family_member(family_id,patent_id,membership_basis,review_state,source_reference_id,added_by_user_id) " +
                        "VALUES (?,?,?,'PENDING_REVIEW',?,?)",
                familyId, request.patentId(), request.membershipBasis().trim(), request.sourceReferenceId(), actor);
        FamilyMembershipResponse response = membership(familyId, request.patentId(), null, null);
        audit.write(actor, "PATENT_FAMILY_MEMBER", familyId, "PATENT_FAMILY_MEMBER_ADDED", null, response);
        return response;
    }

    @Transactional
    public FamilyMembershipResponse decide(long familyId, long patentId, String decision,
                                            Authentication authentication) {
        requireReadableFamily(familyId, authentication);
        long actor = authorizer.requireResource(authentication, "VERIFY", ResourceType.PATENT, patentId);
        requireFamilyPatentScope(familyId, patentId, authentication, "VERIFY");
        FamilyMembershipResponse before = membershipForUpdate(familyId, patentId);
        if (!"PENDING_REVIEW".equals(before.reviewState())) {
            throw new Conflict("Only PENDING_REVIEW family memberships can receive a review decision.",
                    "INVALID_REVIEW_TRANSITION");
        }
        Instant reviewedAt = Instant.now();
        jdbc.update("UPDATE patent_family_member SET review_state=? WHERE family_id=? AND patent_id=?",
                decision, familyId, patentId);
        FamilyMembershipResponse after = membership(familyId, patentId, actor, reviewedAt);
        audit.write(actor, "PATENT_FAMILY_MEMBER", familyId, "PATENT_FAMILY_MEMBER_REVIEWED", before, after);
        return after;
    }

    private PatentFamilyResponse family(long familyId) {
        List<PatentFamilyResponse> rows = jdbc.query("SELECT patent_family_id,name,description,created_by_user_id,created_at " +
                        "FROM patent_family WHERE patent_family_id=?",
                (rs, row) -> new PatentFamilyResponse(rs.getLong(1), rs.getString(2), rs.getString(3),
                        rs.getLong(4), rs.getTimestamp(5).toInstant()), familyId);
        if (rows.isEmpty()) throw new NotFound("Patent family", familyId);
        return rows.getFirst();
    }

    private FamilyMembershipResponse membershipForUpdate(long familyId, long patentId) {
        List<FamilyMembershipResponse> rows = jdbc.query("SELECT family_id,patent_id,membership_basis,review_state,source_reference_id,added_by_user_id,added_at " +
                        "FROM patent_family_member WHERE family_id=? AND patent_id=? FOR UPDATE",
                (rs, row) -> new FamilyMembershipResponse(rs.getLong(1), rs.getLong(2), rs.getString(3),
                        rs.getString(4), rs.getObject(5, Long.class), rs.getLong(6), rs.getTimestamp(7).toInstant(), null, null),
                familyId, patentId);
        if (rows.isEmpty()) throw new NotFound("Patent family membership", familyId + "/" + patentId);
        return rows.getFirst();
    }

    private FamilyMembershipResponse membership(long familyId, long patentId, Long reviewerId, Instant reviewedAt) {
        List<FamilyMembershipResponse> rows = jdbc.query("SELECT family_id,patent_id,membership_basis,review_state,source_reference_id,added_by_user_id,added_at " +
                        "FROM patent_family_member WHERE family_id=? AND patent_id=?",
                (rs, row) -> new FamilyMembershipResponse(rs.getLong(1), rs.getLong(2), rs.getString(3),
                        rs.getString(4), rs.getObject(5, Long.class), rs.getLong(6), rs.getTimestamp(7).toInstant(), reviewerId, reviewedAt),
                familyId, patentId);
        if (rows.isEmpty()) throw new NotFound("Patent family membership", familyId + "/" + patentId);
        return rows.getFirst();
    }

    private void requireExists(String table, String key, long id, String label) {
        Integer count = jdbc.queryForObject("SELECT COUNT(*) FROM " + table + " WHERE " + key + "=?", Integer.class, id);
        if (count == null || count == 0) throw new NotFound(label, id);
    }

    private void requireFamilyPatentScope(long familyId, long patentId, Authentication authentication, String permission) {
        requireExists("patent_family", "patent_family_id", familyId, "Patent family");
        requireExists("patent_record", "patent_id", patentId, "Patent record");
        authorizer.requireResource(authentication, permission, ResourceType.PATENT, patentId);
    }

    private void requireReadableFamily(long familyId, Authentication authentication) {
        var scope = authorizer.readScope(authentication);
        Boolean allowed = jdbc.queryForObject("SELECT EXISTS(SELECT 1 FROM patent_family f WHERE f.patent_family_id=? AND " +
                "(?=TRUE OR EXISTS(SELECT 1 FROM patent_family_member m JOIN portfolio_patent pp ON pp.patent_id=m.patent_id " +
                "JOIN user_role_assignment a ON a.portfolio_id=pp.portfolio_id JOIN role_permission rp ON rp.role_id=a.role_id " +
                "JOIN permission pm ON pm.permission_id=rp.permission_id WHERE m.family_id=f.patent_family_id AND a.user_id=? " +
                "AND a.scope_type='PORTFOLIO' AND (a.expires_at IS NULL OR a.expires_at>UTC_TIMESTAMP(6)) AND pm.permission_key='READ')))" ,
                Boolean.class, familyId, scope.global(), scope.userId());
        if (!Boolean.TRUE.equals(allowed)) {
            Long memberPatent = jdbc.query("SELECT patent_id FROM patent_family_member WHERE family_id=? LIMIT 1",
                    rs -> rs.next() ? rs.getLong(1) : null, familyId);
            if (memberPatent != null) authorizer.requireResource(authentication, "READ", ResourceType.PATENT, memberPatent);
            throw new Forbidden();
        }
    }

    private String clean(String value) { return value == null || value.isBlank() ? null : value.trim(); }
}
