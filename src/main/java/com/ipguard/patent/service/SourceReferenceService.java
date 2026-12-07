package com.ipguard.patent.service;

import com.ipguard.domain.patent.SourceReference;
import com.ipguard.patent.api.PatentApiMapper;
import com.ipguard.patent.api.PatentApiModels.CreateSourceReferenceRequest;
import com.ipguard.patent.api.PatentApiModels.SourceReferenceResponse;
import com.ipguard.product.service.AuditEventWriter;
import com.ipguard.product.service.GlobalPermissionAuthorizer;
import com.ipguard.repository.patent.SourceReferenceRepository;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import static com.ipguard.product.service.ProductApiExceptions.*;

@Service
public class SourceReferenceService {
    private final SourceReferenceRepository sources;
    private final JdbcTemplate jdbc;
    private final GlobalPermissionAuthorizer authorizer;
    private final AuditEventWriter audit;

    public SourceReferenceService(SourceReferenceRepository sources, JdbcTemplate jdbc,
                                  GlobalPermissionAuthorizer authorizer, AuditEventWriter audit) {
        this.sources = sources;
        this.jdbc = jdbc;
        this.authorizer = authorizer;
        this.audit = audit;
    }

    @Transactional
    public SourceReferenceResponse create(CreateSourceReferenceRequest request, Authentication authentication) {
        long actor = authorizer.requireGlobal(authentication, "CREATE_EDIT");
        if (request.dataProviderId() != null) {
            Boolean exists = jdbc.queryForObject("SELECT EXISTS(SELECT 1 FROM data_provider WHERE data_provider_id=?)",
                    Boolean.class, request.dataProviderId());
            if (!Boolean.TRUE.equals(exists)) throw new NotFound("Data provider", request.dataProviderId());
        }
        SourceReference source = sources.saveAndFlush(new SourceReference(request.dataProviderId(),
                request.sourceName().trim(), request.sourceType().trim(), clean(request.uri()),
                clean(request.referenceIdentifier()), request.retrievedAt(), request.effectiveDate(),
                clean(request.citation()), clean(request.contentHash()), clean(request.notes())));
        SourceReferenceResponse response = PatentApiMapper.response(source);
        audit.write(actor, "SOURCE_REFERENCE", source.getSourceReferenceId(), "SOURCE_REFERENCE_CREATED", null, response);
        return response;
    }

    @Transactional(readOnly = true)
    public SourceReferenceResponse get(long id, Authentication authentication) {
        authorizer.requireGlobal(authentication, "READ");
        return sources.findById(id).map(PatentApiMapper::response)
                .orElseThrow(() -> new NotFound("Source reference", id));
    }

    private String clean(String value) { return value == null || value.isBlank() ? null : value.trim(); }
}
