package com.ipguard.patent.service;

import com.ipguard.patent.api.PatentFamilyModels.AddFamilyMemberRequest;
import com.ipguard.patent.api.PatentFamilyModels.CreateFamilyRequest;
import com.ipguard.patent.api.PatentFamilyModels.FamilyMembershipResponse;
import com.ipguard.patent.api.PatentFamilyModels.PatentFamilyResponse;
import com.ipguard.product.service.AuditEventWriter;
import com.ipguard.product.service.GlobalPermissionAuthorizer;
import com.ipguard.product.service.GlobalPermissionAuthorizer.ResourceType;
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

    private String clean(String value) { return value == null || value.isBlank() ? null : value.trim(); }
}
