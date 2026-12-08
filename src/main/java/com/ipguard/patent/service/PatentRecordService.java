package com.ipguard.patent.service;

import com.ipguard.domain.patent.Jurisdiction;
import com.ipguard.domain.patent.PatentIdentifierNormalizer;
import com.ipguard.domain.patent.PatentRecord;
import com.ipguard.patent.api.PatentApiMapper;
import com.ipguard.patent.api.PatentApiModels.CreatePatentRequest;
import com.ipguard.patent.api.PatentApiModels.PatentRecordResponse;
import com.ipguard.patent.api.PatentApiModels.UpdatePatentDescriptionRequest;
import com.ipguard.product.api.ProductApiModels.PageResponse;
import com.ipguard.product.service.AuditEventWriter;
import com.ipguard.product.service.GlobalPermissionAuthorizer;
import com.ipguard.repository.patent.JurisdictionRepository;
import com.ipguard.repository.patent.PatentRecordRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Map;
import java.util.stream.Collectors;

import static com.ipguard.product.service.ProductApiExceptions.*;

@Service
public class PatentRecordService {
    private final PatentRecordRepository patents;
    private final JurisdictionRepository jurisdictions;
    private final GlobalPermissionAuthorizer authorizer;
    private final AuditEventWriter audit;

    public PatentRecordService(PatentRecordRepository patents, JurisdictionRepository jurisdictions,
                               GlobalPermissionAuthorizer authorizer, AuditEventWriter audit) {
        this.patents = patents;
        this.jurisdictions = jurisdictions;
        this.authorizer = authorizer;
        this.audit = audit;
    }

    @Transactional
    public PatentRecordResponse create(CreatePatentRequest request, Authentication authentication) {
        long actor = authorizer.requireGlobal(authentication, "CREATE_EDIT");
        Jurisdiction jurisdiction = jurisdictions.findByCodeAndActiveTrue(request.jurisdictionCode().trim())
                .orElseThrow(() -> new BadRequest("Jurisdiction is unknown or inactive.", "INVALID_JURISDICTION"));
        String normalized = PatentIdentifierNormalizer.normalize(request.identifierDisplay());
        if (normalized.isEmpty() || normalized.length() > 160) {
            throw new BadRequest("identifierDisplay must normalize to between 1 and 160 characters.", "INVALID_IDENTIFIER");
        }
        if (patents.existsByJurisdictionIdAndNormalizedIdentifierAndRecordKind(
                jurisdiction.getJurisdictionId(), normalized, request.recordKind())) {
            throw duplicatePatent(request, normalized);
        }
        PatentRecord patent = patents.saveAndFlush(new PatentRecord(jurisdiction.getJurisdictionId(),
                request.recordKind(), normalized, request.identifierDisplay().trim(), clean(request.title()),
                clean(request.applicant()), clean(request.owner()), request.filingDate(),
                request.publicationDate(), request.grantDate(), actor));
        PatentRecordResponse response = PatentApiMapper.response(patent, jurisdiction.getCode());
        audit.write(actor, "PATENT_RECORD", patent.getPatentId(), "PATENT_RECORD_CREATED", null, response);
        return response;
    }

    @Transactional(readOnly = true)
    public PageResponse<PatentRecordResponse> list(int page, int size, String jurisdictionCode, String recordKind,
                                                    String search, boolean includeArchived, Authentication authentication) {
        authorizer.requireGlobal(authentication, "READ");
        String jurisdictionFilter = clean(jurisdictionCode);
        String kindFilter = clean(recordKind);
        Page<PatentRecord> result = patents.search(jurisdictionFilter, kindFilter, clean(search), includeArchived,
                PageRequest.of(page, size, Sort.by(Sort.Order.asc("identifierDisplay"), Sort.Order.asc("patentId"))));
        Map<Long, String> codes = jurisdictions.findAllById(result.getContent().stream()
                        .map(PatentRecord::getJurisdictionId).distinct().toList())
                .stream().collect(Collectors.toMap(Jurisdiction::getJurisdictionId, Jurisdiction::getCode));
        return new PageResponse<>(result.getContent().stream()
                        .map(patent -> PatentApiMapper.response(patent, codes.get(patent.getJurisdictionId()))).toList(),
                result.getNumber(), result.getSize(), result.getTotalElements(), result.getTotalPages());
    }

    @Transactional(readOnly = true)
    public PatentRecordResponse get(long id, Authentication authentication) {
        authorizer.requireResource(authentication, "READ", GlobalPermissionAuthorizer.ResourceType.PATENT, id);
        return map(find(id));
    }

    @Transactional
    public PatentRecordResponse updateDescription(long id, UpdatePatentDescriptionRequest request,
                                                  Authentication authentication) {
        long actor = authorizer.requireResource(authentication, "CREATE_EDIT", GlobalPermissionAuthorizer.ResourceType.PATENT, id);
        PatentRecord patent = find(id);
        PatentRecordResponse before = map(patent);
        patent.updateDescription(clean(request.title()), clean(request.applicant()), clean(request.owner()),
                request.filingDate(), request.publicationDate(), request.grantDate());
        patents.flush();
        PatentRecordResponse after = map(patent);
        audit.write(actor, "PATENT_RECORD", id, "PATENT_RECORD_UPDATED", before, after);
        return after;
    }

    @Transactional
    public PatentRecordResponse archive(long id, Authentication authentication) {
        long actor = authorizer.requireResource(authentication, "CREATE_EDIT", GlobalPermissionAuthorizer.ResourceType.PATENT, id);
        PatentRecord patent = find(id);
        PatentRecordResponse before = map(patent);
        patent.archive();
        patents.flush();
        PatentRecordResponse after = map(patent);
        audit.write(actor, "PATENT_RECORD", id, "PATENT_RECORD_ARCHIVED", before, after);
        return after;
    }

    private PatentRecord find(long id) {
        return patents.findById(id).orElseThrow(() -> new NotFound("Patent record", id));
    }
    private PatentRecordResponse map(PatentRecord patent) {
        Jurisdiction jurisdiction = jurisdictions.findById(patent.getJurisdictionId())
                .orElseThrow(() -> new IllegalStateException("Patent jurisdiction is missing."));
        return PatentApiMapper.response(patent, jurisdiction.getCode());
    }
    private Duplicate duplicatePatent(CreatePatentRequest request, String normalized) {
        return new Duplicate("A patent record already exists for jurisdiction '" + request.jurisdictionCode().trim()
                + "', normalized identifier '" + normalized + "', and record kind '" + request.recordKind() + "'.",
                "DUPLICATE_PATENT");
    }
    private String clean(String value) { return value == null || value.isBlank() ? null : value.trim(); }
}
