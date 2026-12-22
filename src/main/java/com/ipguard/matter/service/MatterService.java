package com.ipguard.matter.service;

import com.ipguard.matter.api.MatterApiModels.*;
import com.ipguard.product.api.ProductApiModels.PageResponse;
import com.ipguard.product.service.AuditEventWriter;
import com.ipguard.product.service.GlobalPermissionAuthorizer;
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
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TimeZone;

@Service
public class MatterService {
    private static final List<String> TYPES = List.of("LITIGATION", "OPPOSITION", "PARAGRAPH_IV", "OFFICE_ACTION", "OTHER");
    private static final List<String> STATUSES = List.of("OPEN", "ON_HOLD", "CLOSED");
    private final JdbcTemplate jdbc;
    private final GlobalPermissionAuthorizer authorizer;
    private final AuditEventWriter audit;
    private final AppUserRepository users;

    public MatterService(JdbcTemplate jdbc, GlobalPermissionAuthorizer authorizer, AuditEventWriter audit,
                         AppUserRepository users) {
        this.jdbc = jdbc;
        this.authorizer = authorizer;
        this.audit = audit;
        this.users = users;
    }

    @Transactional(readOnly = true)
    public PageResponse<MatterOwnerOptionResponse> ownerOptions(int page, int size, Authentication authentication) {
        authorizer.requireGlobal(authentication, "CREATE_EDIT");
        validatePage(page, size);
        var result = users.findByAccountStatusOrderByDisplayNameAscUserIdAsc("ACTIVE", PageRequest.of(page, size));
        List<MatterOwnerOptionResponse> content = result.getContent().stream()
                .map((OwnerOption user) -> new MatterOwnerOptionResponse(user.getUserId(), user.getDisplayName()))
                .toList();
        return new PageResponse<>(content, result.getNumber(), result.getSize(), result.getTotalElements(),
                result.getTotalPages());
    }

    @Transactional
    public MatterResponse create(CreateMatterRequest request, Authentication authentication) {
        long actor = authorizer.requireGlobal(authentication, "CREATE_EDIT");
        validateType(request.matterType());
        validateOwner(request.ownerUserId());
        validateJurisdiction(request.jurisdictionId());
        if (jdbc.queryForObject("SELECT COUNT(*) FROM legal_matter WHERE matter_number=?", Integer.class,
                request.matterNumber().trim()) > 0) throw new Conflict("A matter with this matterNumber already exists.", "DUPLICATE_MATTER_NUMBER");
        GeneratedKeyHolder key = new GeneratedKeyHolder();
        jdbc.update(connection -> {
            PreparedStatement ps = connection.prepareStatement("INSERT INTO legal_matter " +
                    "(jurisdiction_id,matter_number,title,matter_type,status,owner_user_id,confidentiality_classification,opened_on) " +
                    "VALUES (?,?,?,?,'OPEN',?,?,?)", Statement.RETURN_GENERATED_KEYS);
            nullableLong(ps, 1, request.jurisdictionId());
            ps.setString(2, request.matterNumber().trim()); ps.setString(3, request.title().trim());
            ps.setString(4, normalize(request.matterType())); ps.setLong(5, request.ownerUserId());
            ps.setString(6, request.confidentialityClassification().trim()); ps.setObject(7, request.openedOn());
            return ps;
        }, key);
        long id = key.getKey().longValue();
        MatterResponse response = find(id);
        audit.write(actor, "LEGAL_MATTER", id, "LEGAL_MATTER_CREATED", null, response);
        return response;
    }

    @Transactional(readOnly = true)
    public PageResponse<MatterResponse> list(int page, int size, String status, String type, Long owner,
                                              Authentication authentication) {
        validatePage(page, size);
        if (status != null) validateEnum(status, STATUSES, "INVALID_MATTER_STATUS");
        if (type != null) validateType(type);
        Long userId = authorizer.queryUserId(authentication);
        List<Object> args = new ArrayList<>();
        StringBuilder where = new StringBuilder(" WHERE ").append(authorizer.matterAccessPredicate("m"));
        authorizer.addMatterScopeArguments(args, userId == null ? 0L : userId, "READ");
        if (status != null) { where.append(" AND m.status=?"); args.add(normalize(status)); }
        if (type != null) { where.append(" AND m.matter_type=?"); args.add(normalize(type)); }
        if (owner != null) { where.append(" AND m.owner_user_id=?"); args.add(owner); }
        Long count = jdbc.queryForObject("SELECT COUNT(*) FROM legal_matter m" + where, Long.class, args.toArray());
        args.add(size); args.add((long) page * size);
        List<MatterResponse> content = jdbc.query("SELECT " + COLUMNS + " FROM legal_matter m" + where +
                        " ORDER BY m.updated_at DESC,m.matter_id DESC LIMIT ? OFFSET ?", this::map, args.toArray());
        return new PageResponse<>(content, page, size, count == null ? 0L : count,
                (int) Math.ceil((count == null ? 0L : count) / (double) size));
    }

    @Transactional(readOnly = true)
    public MatterResponse get(long id, Authentication authentication) {
        authorizer.requireMatter(authentication, "READ", id);
        return find(id);
    }

    @Transactional
    public MatterResponse update(long id, UpdateMatterRequest request, Authentication authentication) {
        long actor = authorizer.requireMatter(authentication, "CREATE_EDIT", id);
        validateType(request.matterType()); validateOwner(request.ownerUserId()); validateJurisdiction(request.jurisdictionId());
        MatterResponse before = find(id);
        if (jdbc.queryForObject("SELECT COUNT(*) FROM legal_matter WHERE matter_number=? AND matter_id<>?", Integer.class,
                request.matterNumber().trim(), id) > 0)
            throw new Conflict("A matter with this matterNumber already exists.", "DUPLICATE_MATTER_NUMBER");
        if (before.closedOn() != null && request.openedOn().isAfter(before.closedOn()))
            throw new BadRequest("openedOn cannot be after closedOn.", "INVALID_MATTER_DATES");
        jdbc.update("UPDATE legal_matter SET jurisdiction_id=?,matter_number=?,title=?,matter_type=?,owner_user_id=?," +
                        "confidentiality_classification=?,opened_on=? WHERE matter_id=?",
                request.jurisdictionId(), request.matterNumber().trim(), request.title().trim(), normalize(request.matterType()),
                request.ownerUserId(), request.confidentialityClassification().trim(), request.openedOn(), id);
        MatterResponse after = find(id);
        audit.write(actor, "LEGAL_MATTER", id, "LEGAL_MATTER_UPDATED", before, after);
        return after;
    }

    @Transactional
    public MatterResponse transition(long id, String requested, Authentication authentication) {
        long actor = authorizer.requireMatter(authentication, "CREATE_EDIT", id);
        String target = normalize(requested);
        validateEnum(target, STATUSES, "INVALID_MATTER_STATUS");
        MatterResponse before = findForUpdate(id);
        LocalDate closeDate = LocalDate.now(java.time.Clock.systemUTC());
        if (target.equals("CLOSED") && closeDate.isBefore(before.openedOn()))
            throw new BadRequest("A matter cannot close before its openedOn date.", "INVALID_MATTER_DATES");
        boolean valid = switch (before.status()) {
            case "OPEN" -> target.equals("ON_HOLD") || target.equals("CLOSED");
            case "ON_HOLD" -> target.equals("OPEN") || target.equals("CLOSED");
            default -> false;
        };
        if (!valid) throw new Conflict("The requested matter status transition is not allowed.", "INVALID_MATTER_TRANSITION");
        jdbc.update("UPDATE legal_matter SET status=?,closed_on=? WHERE matter_id=?",
                target, target.equals("CLOSED") ? closeDate : null, id);
        MatterResponse after = find(id);
        audit.write(actor, "LEGAL_MATTER", id, "LEGAL_MATTER_STATUS_CHANGED", before, after);
        return after;
    }

    @Transactional
    public void linkProduct(long matterId, long productId, MatterLinkRequest request, Authentication authentication) {
        link("matter_product", "product_id", "MATTER_PRODUCT", "PRODUCT", matterId, productId,
                request == null ? null : request.relationshipNote(), authentication);
    }

    @Transactional
    public void linkPatent(long matterId, long patentId, MatterLinkRequest request, Authentication authentication) {
        link("matter_patent", "patent_id", "MATTER_PATENT", "PATENT", matterId, patentId,
                request == null ? null : request.relationshipNote(), authentication);
    }

    @Transactional
    public void linkProtection(long matterId, long protectionId, MatterLinkRequest request, Authentication authentication) {
        link("matter_protection", "protection_record_id", "MATTER_PROTECTION", "PROTECTION", matterId, protectionId,
                request == null ? null : request.relationshipNote(), authentication);
    }

    @Transactional(readOnly = true)
    public List<ProductLinkResponse> products(long matterId, Authentication authentication) {
        authorizer.requireMatter(authentication, "READ", matterId);
        return jdbc.query("SELECT p.product_id,p.product_code,p.name,mp.relationship_note,mp.added_at " +
                        "FROM matter_product mp JOIN product p ON p.product_id=mp.product_id WHERE mp.matter_id=? ORDER BY p.product_code",
                (rs, n) -> new ProductLinkResponse(rs.getLong(1), rs.getString(2), rs.getString(3), rs.getString(4), instant(rs, 5)), matterId);
    }

    @Transactional(readOnly = true)
    public List<PatentLinkResponse> patents(long matterId, Authentication authentication) {
        authorizer.requireMatter(authentication, "READ", matterId);
        return jdbc.query("SELECT p.patent_id,j.code,p.identifier_display,p.title,mp.relationship_note,mp.added_at " +
                        "FROM matter_patent mp JOIN patent_record p ON p.patent_id=mp.patent_id " +
                        "JOIN jurisdiction j ON j.jurisdiction_id=p.jurisdiction_id WHERE mp.matter_id=? ORDER BY p.patent_id",
                (rs, n) -> new PatentLinkResponse(rs.getLong(1), rs.getString(2), rs.getString(3), rs.getString(4),
                        rs.getString(5), instant(rs, 6)), matterId);
    }

    @Transactional(readOnly = true)
    public List<ProtectionLinkResponse> protections(long matterId, Authentication authentication) {
        authorizer.requireMatter(authentication, "READ", matterId);
        return jdbc.query("SELECT p.protection_record_id,p.external_identifier,p.title,mp.relationship_note,mp.added_at " +
                        "FROM matter_protection mp JOIN protection_record p ON p.protection_record_id=mp.protection_record_id " +
                        "WHERE mp.matter_id=? ORDER BY p.protection_record_id",
                (rs, n) -> new ProtectionLinkResponse(rs.getLong(1), rs.getString(2), rs.getString(3), rs.getString(4), instant(rs, 5)), matterId);
    }

    private void link(String table, String targetColumn, String entityType, String kind, long matterId,
                      long targetId, String note, Authentication authentication) {
        long actor = authorizer.requireMatter(authentication, "CREATE_EDIT", matterId);
        String targetTable = switch (kind) { case "PRODUCT" -> "product"; case "PATENT" -> "patent_record"; default -> "protection_record"; };
        String targetPk = kind.equals("PROTECTION") ? "protection_record_id" : kind.equals("PATENT") ? "patent_id" : "product_id";
        if (jdbc.queryForObject("SELECT COUNT(*) FROM " + targetTable + " WHERE " + targetPk + "=?", Integer.class, targetId) == 0)
            throw new NotFound(kind.toLowerCase(Locale.ROOT), targetId);
        String sql = "SELECT relationship_note,added_by_user_id,added_at FROM " + table + " WHERE matter_id=? AND " + targetColumn + "=?";
        var old = jdbc.query(sql, rs -> rs.next() ? Map.of("relationshipNote", rs.getString(1) == null ? "" : rs.getString(1),
                "addedByUserId", rs.getObject(2) == null ? 0L : rs.getLong(2), "addedAt", instant(rs, 3)) : null, matterId, targetId);
        if (old == null) {
            jdbc.update("INSERT INTO " + table + "(matter_id," + targetColumn + ",relationship_note,added_by_user_id) VALUES (?,?,?,?)",
                    matterId, targetId, clean(note), actor);
            audit.write(actor, entityType, matterId, entityType + "_LINKED", null,
                    Map.of("matterId", matterId, targetColumn, targetId, "relationshipNote", note == null ? "" : note));
        } else {
            jdbc.update("UPDATE " + table + " SET relationship_note=?,added_by_user_id=?,added_at=UTC_TIMESTAMP(6) WHERE matter_id=? AND " + targetColumn + "=?",
                    clean(note), actor, matterId, targetId);
            audit.write(actor, entityType, matterId, entityType + "_UPDATED", old,
                    Map.of("matterId", matterId, targetColumn, targetId, "relationshipNote", note == null ? "" : note));
        }
    }

    private MatterResponse find(long id) {
        return jdbc.query("SELECT " + COLUMNS + " FROM legal_matter m WHERE m.matter_id=?", this::map, id)
                .stream().findFirst().orElseThrow(() -> new NotFound("Legal matter", id));
    }

    private MatterResponse findForUpdate(long id) {
        return jdbc.query("SELECT " + COLUMNS + " FROM legal_matter m WHERE m.matter_id=? FOR UPDATE", this::map, id)
                .stream().findFirst().orElseThrow(() -> new NotFound("Legal matter", id));
    }

    private MatterResponse map(java.sql.ResultSet rs, int row) throws java.sql.SQLException {
        return new MatterResponse(rs.getLong("matter_id"), (Long) rs.getObject("jurisdiction_id"), rs.getString("matter_number"),
                rs.getString("title"), rs.getString("matter_type"), rs.getString("status"), rs.getLong("owner_user_id"),
                rs.getString("confidentiality_classification"), rs.getObject("opened_on", LocalDate.class),
                rs.getObject("closed_on", LocalDate.class), instant(rs, "created_at"), instant(rs, "updated_at"));
    }

    private static final String COLUMNS = "m.matter_id,m.jurisdiction_id,m.matter_number,m.title,m.matter_type,m.status," +
            "m.owner_user_id,m.confidentiality_classification,m.opened_on,m.closed_on,m.created_at,m.updated_at";
    private static Instant instant(java.sql.ResultSet rs, int column) throws java.sql.SQLException { return rs.getTimestamp(column, utc()).toInstant(); }
    private static Instant instant(java.sql.ResultSet rs, String column) throws java.sql.SQLException { return rs.getTimestamp(column, utc()).toInstant(); }
    private static Calendar utc() { return Calendar.getInstance(TimeZone.getTimeZone("UTC")); }
    private static void nullableLong(PreparedStatement ps, int at, Long value) throws java.sql.SQLException {
        if (value == null) ps.setNull(at, java.sql.Types.BIGINT); else ps.setLong(at, value);
    }
    private void validateOwner(long id) {
        Boolean active = jdbc.query("SELECT account_status='ACTIVE' FROM app_user WHERE user_id=?", rs -> rs.next() ? rs.getBoolean(1) : null, id);
        if (active == null) throw new NotFound("User", id);
        if (!active) throw new BadRequest("The matter owner must be an active user.", "INACTIVE_MATTER_OWNER");
    }
    private void validateJurisdiction(Long id) {
        if (id != null && jdbc.queryForObject("SELECT COUNT(*) FROM jurisdiction WHERE jurisdiction_id=?", Integer.class, id) == 0)
            throw new NotFound("Jurisdiction", id);
    }
    private void validateType(String value) { validateEnum(value, TYPES, "INVALID_MATTER_TYPE"); }
    private void validateEnum(String value, List<String> values, String code) {
        if (value == null || !values.contains(normalize(value))) throw new BadRequest("The requested value is not supported.", code);
    }
    private String normalize(String value) { return value == null ? null : value.trim().toUpperCase(Locale.ROOT); }
    private String clean(String value) { return value == null || value.isBlank() ? null : value.trim(); }
    private void validatePage(int page, int size) {
        if (page < 0 || size < 1 || size > 100) throw new BadRequest("Invalid pagination parameters.", "INVALID_PAGINATION");
    }
}
