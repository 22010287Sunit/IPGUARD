package com.ipguard.protection.service;

import com.ipguard.domain.patent.Jurisdiction;
import com.ipguard.domain.product.Product;
import com.ipguard.domain.protection.ProtectionProduct;
import com.ipguard.domain.protection.ProtectionProductId;
import com.ipguard.domain.protection.ProtectionRecord;
import com.ipguard.domain.protection.ProtectionType;
import com.ipguard.protection.api.ProtectionApiMapper;
import com.ipguard.protection.api.ProtectionApiModels.ProtectionProductRequest;
import com.ipguard.protection.api.ProtectionApiModels.ProtectionProductResponse;
import com.ipguard.protection.api.ProtectionApiModels.ProtectionRecordRequest;
import com.ipguard.protection.api.ProtectionApiModels.ProtectionRecordResponse;
import com.ipguard.protection.api.ProtectionApiModels.ProtectionTypeResponse;
import com.ipguard.product.service.AuditEventWriter;
import com.ipguard.product.service.GlobalPermissionAuthorizer;
import com.ipguard.product.api.ProductApiModels.PageResponse;
import com.ipguard.product.service.ProductApiExceptions.BadRequest;
import com.ipguard.product.service.ProductApiExceptions.Conflict;
import com.ipguard.product.service.ProductApiExceptions.NotFound;
import com.ipguard.repository.patent.JurisdictionRepository;
import com.ipguard.repository.patent.SourceReferenceRepository;
import com.ipguard.repository.product.ProductRepository;
import com.ipguard.repository.protection.ProtectionProductRepository;
import com.ipguard.repository.protection.ProtectionRecordRepository;
import com.ipguard.repository.protection.ProtectionTypeRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;

@Service
public class ProtectionRecordService {
    private final ProtectionRecordRepository records;
    private final ProtectionTypeRepository types;
    private final JurisdictionRepository jurisdictions;
    private final ProductRepository products;
    private final ProtectionProductRepository associations;
    private final SourceReferenceRepository sources;
    private final GlobalPermissionAuthorizer authorizer;
    private final AuditEventWriter audit;

    public ProtectionRecordService(ProtectionRecordRepository records, ProtectionTypeRepository types,
            JurisdictionRepository jurisdictions, ProductRepository products,
            ProtectionProductRepository associations, SourceReferenceRepository sources,
            GlobalPermissionAuthorizer authorizer, AuditEventWriter audit) {
        this.records = records;
        this.types = types;
        this.jurisdictions = jurisdictions;
        this.products = products;
        this.associations = associations;
        this.sources = sources;
        this.authorizer = authorizer;
        this.audit = audit;
    }

    @Transactional(readOnly = true)
    public List<ProtectionTypeResponse> types(Authentication authentication) {
        authorizer.requireGlobal(authentication, "READ");
        return types.findByActiveTrueOrderByLabelAsc().stream().map(ProtectionApiMapper::type).toList();
    }

    @Transactional
    public ProtectionRecordResponse create(ProtectionRecordRequest request, Authentication authentication) {
        long actor = authorizer.requireGlobal(authentication, "CREATE_EDIT");
        Jurisdiction jurisdiction = jurisdiction(request.jurisdictionCode());
        ProtectionType type = protectionType(request.protectionTypeCode());
        ensureRecordType(type);
        ProtectionRecord record = records.saveAndFlush(new ProtectionRecord(jurisdiction.getJurisdictionId(),
                type.getProtectionTypeId(), clean(request.externalIdentifier()), clean(request.title()),
                clean(request.authority())));
        ProtectionRecordResponse response = response(record, jurisdiction.getCode(), type);
        audit.write(actor, "PROTECTION_RECORD", record.getProtectionRecordId(),
                "PROTECTION_RECORD_CREATED", null, response);
        return response;
    }

    @Transactional(readOnly = true)
    public PageResponse<ProtectionRecordResponse> list(int page, int size, String jurisdictionCode,
            String protectionTypeCode, Long productId, String status, LocalDate dateFrom, LocalDate dateTo,
            boolean includeArchived, Authentication authentication) {
        var scope = authorizer.readScope(authentication);
        if (dateFrom != null && dateTo != null && dateFrom.isAfter(dateTo)) {
            throw new BadRequest("dateFrom must be on or before dateTo.", "INVALID_DATE_RANGE");
        }
        String jurisdictionFilter = cleanUpper(jurisdictionCode);
        String typeFilter = cleanUpper(protectionTypeCode);
        String statusFilter = clean(status);
        if (productId != null && !products.existsById(productId)) throw new NotFound("Product", productId);
        Page<ProtectionRecord> result = records.searchAuthorized(jurisdictionFilter, typeFilter, productId, statusFilter,
                dateFrom, dateTo, includeArchived, scope.global(), scope.userId(), PageRequest.of(page, size));
        List<ProtectionRecordResponse> content = recordResponses(result.getContent());
        return new PageResponse<>(content, result.getNumber(), result.getSize(),
                result.getTotalElements(), result.getTotalPages());
    }

    @Transactional(readOnly = true)
    public ProtectionRecordResponse get(long id, Authentication authentication) {
        authorizer.requireResource(authentication, "READ", GlobalPermissionAuthorizer.ResourceType.PROTECTION_RECORD, id);
        return response(findRecord(id));
    }

    @Transactional
    public ProtectionRecordResponse update(long id, ProtectionRecordRequest request,
                                           Authentication authentication) {
        long actor = authorizer.requireResource(authentication, "CREATE_EDIT", GlobalPermissionAuthorizer.ResourceType.PROTECTION_RECORD, id);
        ProtectionRecord record = findRecord(id);
        ProtectionRecordResponse before = response(record);
        Jurisdiction jurisdiction = jurisdiction(request.jurisdictionCode());
        ProtectionType type = protectionType(request.protectionTypeCode());
        ensureRecordType(type);
        record.update(jurisdiction.getJurisdictionId(), type.getProtectionTypeId(),
                clean(request.externalIdentifier()), clean(request.title()), clean(request.authority()));
        records.flush();
        ProtectionRecordResponse after = response(record, jurisdiction.getCode(), type);
        audit.write(actor, "PROTECTION_RECORD", id, "PROTECTION_RECORD_UPDATED", before, after);
        return after;
    }

    @Transactional
    public ProtectionRecordResponse archive(long id, Authentication authentication) {
        long actor = authorizer.requireResource(authentication, "CREATE_EDIT", GlobalPermissionAuthorizer.ResourceType.PROTECTION_RECORD, id);
        ProtectionRecord record = findRecord(id);
        ProtectionRecordResponse before = response(record);
        record.archive();
        records.flush();
        ProtectionRecordResponse after = response(record);
        audit.write(actor, "PROTECTION_RECORD", id, "PROTECTION_RECORD_ARCHIVED", before, after);
        return after;
    }

    @Transactional
    public ProtectionProductResponse addProduct(long recordId, long productId,
            ProtectionProductRequest request, Authentication authentication) {
        long actor = authorizer.requireResource(authentication, "CREATE_EDIT", GlobalPermissionAuthorizer.ResourceType.PROTECTION_RECORD, recordId);
        authorizer.requireResource(authentication, "CREATE_EDIT", GlobalPermissionAuthorizer.ResourceType.PRODUCT, productId);
        ProtectionRecord record = findRecord(recordId);
        if (record.isArchived()) throw new Conflict("Products cannot be associated with an archived protection record.", "ARCHIVED_RECORD");
        Product product = products.findById(productId).orElseThrow(() -> new NotFound("Product", productId));
        if (!"ACTIVE".equals(product.getStatus())) throw new Conflict("Archived products cannot be associated.", "ARCHIVED_RECORD");
        ProtectionProductId id = new ProtectionProductId(recordId, productId);
        if (associations.existsById(id)) throw new Conflict("This product is already associated with the protection record.", "DUPLICATE_PROTECTION_PRODUCT");
        Long sourceReferenceId = validateSource(request.sourceReferenceId());
        ProtectionProduct association = associations.saveAndFlush(new ProtectionProduct(recordId, productId,
                clean(request.associationBasis()), sourceReferenceId, clean(request.reviewState())));
        ProtectionProductResponse response = ProtectionApiMapper.product(association);
        audit.write(actor, "PROTECTION_RECORD", recordId, "PROTECTION_PRODUCT_ASSOCIATED", null, response);
        return response;
    }

    @Transactional(readOnly = true)
    public PageResponse<ProtectionProductResponse> listProducts(long recordId, int page, int size,
            Authentication authentication) {
        authorizer.requireResource(authentication, "READ", GlobalPermissionAuthorizer.ResourceType.PROTECTION_RECORD, recordId);
        findRecord(recordId);
        Page<ProtectionProduct> result = associations.findByIdProtectionRecordId(recordId,
                PageRequest.of(page, size, Sort.by(Sort.Order.desc("createdAt"),
                        Sort.Order.asc("id.productId"))));
        return associationPage(result);
    }

    @Transactional(readOnly = true)
    public PageResponse<ProtectionProductResponse> listForProduct(long productId, int page, int size,
            Authentication authentication) {
        authorizer.requireResource(authentication, "READ", GlobalPermissionAuthorizer.ResourceType.PRODUCT, productId);
        if (!products.existsById(productId)) throw new NotFound("Product", productId);
        Page<ProtectionProduct> result = associations.findByIdProductId(productId,
                PageRequest.of(page, size, Sort.by(Sort.Order.desc("createdAt"),
                        Sort.Order.asc("id.protectionRecordId"))));
        return associationPage(result);
    }

    @Transactional
    public ProtectionProductResponse updateProduct(long recordId, long productId,
            ProtectionProductRequest request, Authentication authentication) {
        long actor = authorizer.requireResource(authentication, "CREATE_EDIT", GlobalPermissionAuthorizer.ResourceType.PRODUCT, productId);
        authorizer.requireResource(authentication, "CREATE_EDIT", GlobalPermissionAuthorizer.ResourceType.PROTECTION_RECORD, recordId);
        ProtectionProduct association = associations.findById(new ProtectionProductId(recordId, productId))
                .orElseThrow(() -> new NotFound("Protection product association", recordId + "/" + productId));
        ProtectionProductResponse before = ProtectionApiMapper.product(association);
        Long sourceReferenceId = validateSource(request.sourceReferenceId());
        association.update(clean(request.associationBasis()), sourceReferenceId, clean(request.reviewState()));
        associations.flush();
        ProtectionProductResponse after = ProtectionApiMapper.product(association);
        audit.write(actor, "PROTECTION_RECORD", recordId, "PROTECTION_PRODUCT_UPDATED", before, after);
        return after;
    }

    @Transactional
    public void removeProduct(long recordId, long productId, Authentication authentication) {
        long actor = authorizer.requireResource(authentication, "CREATE_EDIT", GlobalPermissionAuthorizer.ResourceType.PRODUCT, productId);
        authorizer.requireResource(authentication, "CREATE_EDIT", GlobalPermissionAuthorizer.ResourceType.PROTECTION_RECORD, recordId);
        ProtectionProduct association = associations.findById(new ProtectionProductId(recordId, productId))
                .orElseThrow(() -> new NotFound("Protection product association", recordId + "/" + productId));
        ProtectionProductResponse before = ProtectionApiMapper.product(association);
        associations.delete(association);
        associations.flush();
        audit.write(actor, "PROTECTION_RECORD", recordId, "PROTECTION_PRODUCT_REMOVED", before, null);
    }

    @Transactional(readOnly = true)
    public ProtectionProductResponse getProduct(long recordId, long productId, Authentication authentication) {
        authorizer.requireResource(authentication, "READ", GlobalPermissionAuthorizer.ResourceType.PRODUCT, productId);
        authorizer.requireResource(authentication, "READ", GlobalPermissionAuthorizer.ResourceType.PROTECTION_RECORD, recordId);
        return associations.findById(new ProtectionProductId(recordId, productId))
                .map(ProtectionApiMapper::product)
                .orElseThrow(() -> new NotFound("Protection product association", recordId + "/" + productId));
    }

    private ProtectionRecord findRecord(long id) {
        return records.findById(id).orElseThrow(() -> new NotFound("Protection record", id));
    }

    private Jurisdiction jurisdiction(String code) {
        String normalized = cleanUpper(code);
        return jurisdictions.findByCodeAndActiveTrue(normalized)
                .orElseThrow(() -> new NotFound("Active jurisdiction", normalized));
    }

    private ProtectionType protectionType(String code) {
        String normalized = cleanUpper(code);
        return types.findByCodeAndActiveTrue(normalized)
                .orElseThrow(() -> new NotFound("Active protection type", normalized));
    }

    private void ensureRecordType(ProtectionType type) {
        if ("PATENT_TERM_REFERENCE".equals(type.getCode())) {
            throw new BadRequest("PATENT_TERM_REFERENCE is a timeline label only and cannot be used for a protection record.",
                    "INVALID_PROTECTION_TYPE");
        }
    }

    private Long validateSource(Long sourceReferenceId) {
        if (sourceReferenceId != null && !sources.existsById(sourceReferenceId)) {
            throw new NotFound("Source reference", sourceReferenceId);
        }
        return sourceReferenceId;
    }

    private ProtectionRecordResponse response(ProtectionRecord record) {
        Jurisdiction jurisdiction = jurisdictions.findById(record.getJurisdictionId())
                .orElseThrow(() -> new NotFound("Jurisdiction", record.getJurisdictionId()));
        ProtectionType type = types.findById(record.getProtectionTypeId())
                .orElseThrow(() -> new NotFound("Protection type", record.getProtectionTypeId()));
        return response(record, jurisdiction.getCode(), type);
    }

    private ProtectionRecordResponse response(ProtectionRecord record, String jurisdictionCode, ProtectionType type) {
        return ProtectionApiMapper.record(record, jurisdictionCode, type);
    }

    private List<ProtectionRecordResponse> recordResponses(List<ProtectionRecord> values) {
        if (values.isEmpty()) return List.of();
        Collection<Long> jurisdictionIds = values.stream().map(ProtectionRecord::getJurisdictionId).distinct().toList();
        Collection<Long> typeIds = values.stream().map(ProtectionRecord::getProtectionTypeId).distinct().toList();
        Map<Long, String> jurisdictionCodes = jurisdictions.findAllById(jurisdictionIds).stream()
                .collect(Collectors.toMap(Jurisdiction::getJurisdictionId, Jurisdiction::getCode));
        Map<Long, ProtectionType> typesById = types.findAllById(typeIds).stream()
                .collect(Collectors.toMap(ProtectionType::getProtectionTypeId, type -> type));
        return values.stream().map(record -> response(record, jurisdictionCodes.get(record.getJurisdictionId()),
                typesById.get(record.getProtectionTypeId()))).toList();
    }

    private PageResponse<ProtectionProductResponse> associationPage(Page<ProtectionProduct> result) {
        return new PageResponse<>(result.getContent().stream().map(ProtectionApiMapper::product).toList(),
                result.getNumber(), result.getSize(), result.getTotalElements(), result.getTotalPages());
    }

    private String clean(String value) { return value == null || value.isBlank() ? null : value.trim(); }
    private String cleanUpper(String value) {
        String cleaned = clean(value);
        return cleaned == null ? null : cleaned.toUpperCase(Locale.ROOT);
    }
}
