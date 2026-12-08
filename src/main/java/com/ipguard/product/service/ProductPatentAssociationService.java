package com.ipguard.product.service;

import com.ipguard.domain.identity.AppUser;
import com.ipguard.domain.patent.Jurisdiction;
import com.ipguard.domain.patent.PatentRecord;
import com.ipguard.domain.patent.SourceReference;
import com.ipguard.domain.product.Product;
import com.ipguard.domain.product.ProductPatentAssociation;
import com.ipguard.domain.product.ProductPatentReviewState;
import com.ipguard.patent.api.PatentApiModels.SourceReferenceResponse;
import com.ipguard.product.api.AssociationDisclaimer;
import com.ipguard.product.api.ProductPatentAssociationModels.AssociationPageResponse;
import com.ipguard.product.api.ProductPatentAssociationModels.AssociationResponse;
import com.ipguard.product.api.ProductPatentAssociationModels.CreateRequest;
import com.ipguard.product.api.ProductPatentAssociationModels.DecisionRequest;
import com.ipguard.product.api.ProductPatentAssociationModels.SourceReferenceSummary;
import com.ipguard.product.api.ProductPatentAssociationModels.UpdateRequest;
import com.ipguard.product.service.ProductApiExceptions.BadRequest;
import com.ipguard.product.service.ProductApiExceptions.Conflict;
import com.ipguard.product.service.ProductApiExceptions.Duplicate;
import com.ipguard.product.service.ProductApiExceptions.NotFound;
import com.ipguard.repository.identity.AppUserRepository;
import com.ipguard.repository.patent.JurisdictionRepository;
import com.ipguard.repository.patent.PatentRecordRepository;
import com.ipguard.repository.patent.SourceReferenceRepository;
import com.ipguard.repository.product.ProductPatentAssociationRepository;
import com.ipguard.repository.product.ProductRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;

@Service
public class ProductPatentAssociationService {
    private final ProductPatentAssociationRepository associations;
    private final ProductRepository products;
    private final PatentRecordRepository patents;
    private final JurisdictionRepository jurisdictions;
    private final SourceReferenceRepository sources;
    private final AppUserRepository users;
    private final GlobalPermissionAuthorizer authorizer;
    private final AuditEventWriter audit;

    public ProductPatentAssociationService(ProductPatentAssociationRepository associations,
            ProductRepository products, PatentRecordRepository patents, JurisdictionRepository jurisdictions,
            SourceReferenceRepository sources, AppUserRepository users,
            GlobalPermissionAuthorizer authorizer, AuditEventWriter audit) {
        this.associations = associations;
        this.products = products;
        this.patents = patents;
        this.jurisdictions = jurisdictions;
        this.sources = sources;
        this.users = users;
        this.authorizer = authorizer;
        this.audit = audit;
    }

    @Transactional
    public AssociationResponse create(long productId, CreateRequest request, Authentication authentication) {
        long actor = authorizer.requireResource(authentication, "CREATE_EDIT",
                GlobalPermissionAuthorizer.ResourceType.PRODUCT, productId);
        authorizer.requireResource(authentication, "CREATE_EDIT",
                GlobalPermissionAuthorizer.ResourceType.PATENT, request.getPatentId());
        Product product = products.findById(productId).orElseThrow(() -> new NotFound("Product", productId));
        PatentRecord patent = patents.findById(request.getPatentId())
                .orElseThrow(() -> new NotFound("Patent record", request.getPatentId()));
        if (!"ACTIVE".equals(product.getStatus()) || patent.isArchived()) {
            throw new Conflict("Associations cannot be created for archived records.", "ARCHIVED_RECORD");
        }
        String associationType = request.getAssociationType().trim().toUpperCase(Locale.ROOT);
        if (associationType.isBlank() || associationType.length() > 40) {
            throw new BadRequest("associationType must contain 1 to 40 characters after normalization.", "INVALID_REQUEST");
        }
        if (associations.existsByProductIdAndPatentIdAndAssociationType(productId, patent.getPatentId(), associationType)) {
            throw duplicateAssociation(productId, patent.getPatentId(), associationType);
        }
        Long sourceReferenceId = request.getSourceReferenceId();
        if (sourceReferenceId != null && !sources.existsById(sourceReferenceId)) {
            throw new NotFound("Source reference", sourceReferenceId);
        }
        ProductPatentAssociation association = associations.saveAndFlush(new ProductPatentAssociation(
                productId, patent.getPatentId(), sourceReferenceId, actor, associationType, request.getRationale()));
        AssociationResponse response = response(association);
        audit.write(actor, "PRODUCT_PATENT", association.getProductPatentId(),
                "PRODUCT_PATENT_ASSOCIATION_CREATED", null, response);
        return response;
    }

    @Transactional(readOnly = true)
    public AssociationPageResponse listForProduct(long productId, int page, int size,
            boolean includeArchived, Authentication authentication) {
        authorizer.requireGlobal(authentication, "READ");
        authorizer.requireResource(authentication, "READ", GlobalPermissionAuthorizer.ResourceType.PRODUCT, productId);
        if (!products.existsById(productId)) throw new NotFound("Product", productId);
        Page<ProductPatentAssociation> result = associations.findForProduct(productId, includeArchived,
                pageRequest(page, size));
        return page(result);
    }

    @Transactional(readOnly = true)
    public AssociationPageResponse listForPatent(long patentId, int page, int size,
            boolean includeArchived, Authentication authentication) {
        authorizer.requireGlobal(authentication, "READ");
        authorizer.requireResource(authentication, "READ", GlobalPermissionAuthorizer.ResourceType.PATENT, patentId);
        if (!patents.existsById(patentId)) throw new NotFound("Patent record", patentId);
        Page<ProductPatentAssociation> result = associations.findForPatent(patentId, includeArchived,
                pageRequest(page, size));
        return page(result);
    }

    @Transactional(readOnly = true)
    public AssociationResponse get(long id, boolean includeArchived, Authentication authentication) {
        ProductPatentAssociation association = find(id);
        authorizer.requireResource(authentication, "READ", GlobalPermissionAuthorizer.ResourceType.PRODUCT,
                association.getProductId());
        authorizer.requireResource(authentication, "READ", GlobalPermissionAuthorizer.ResourceType.PATENT,
                association.getPatentId());
        Product product = products.findById(association.getProductId())
                .orElseThrow(() -> new NotFound("Product", association.getProductId()));
        PatentRecord patent = patents.findById(association.getPatentId())
                .orElseThrow(() -> new NotFound("Patent record", association.getPatentId()));
        if (!includeArchived && (!"ACTIVE".equals(product.getStatus()) || patent.isArchived())) {
            throw new NotFound("Product-patent association", id);
        }
        return response(association);
    }

    @Transactional
    public AssociationResponse update(long id, UpdateRequest request, Authentication authentication) {
        ProductPatentAssociation association = find(id);
        long actor = authorizer.requireResource(authentication, "CREATE_EDIT",
                GlobalPermissionAuthorizer.ResourceType.PRODUCT, association.getProductId());
        authorizer.requireResource(authentication, "CREATE_EDIT", GlobalPermissionAuthorizer.ResourceType.PATENT,
                association.getPatentId());
        if (!request.isRationaleProvided() && !request.isSourceReferenceProvided()) {
            throw new BadRequest("Supply rationale, sourceReferenceId, or both.", "INVALID_REQUEST");
        }
        AssociationResponse before = response(association);
        if (request.isRationaleProvided()) association.updateRationale(request.getRationale());
        if (request.isSourceReferenceProvided()) {
            Long sourceReferenceId = request.getSourceReferenceId();
            if (sourceReferenceId != null && !sources.existsById(sourceReferenceId)) {
                throw new NotFound("Source reference", sourceReferenceId);
            }
            association.updateSourceReference(sourceReferenceId);
        }
        associations.flush();
        AssociationResponse after = response(association);
        audit.write(actor, "PRODUCT_PATENT", id, "PRODUCT_PATENT_ASSOCIATION_UPDATED", before, after);
        return after;
    }

    @Transactional
    public AssociationResponse decide(long id, DecisionRequest request, Authentication authentication) {
        ProductPatentAssociation association = find(id);
        long actor = authorizer.requireResource(authentication, "VERIFY",
                GlobalPermissionAuthorizer.ResourceType.PRODUCT, association.getProductId());
        authorizer.requireResource(authentication, "VERIFY", GlobalPermissionAuthorizer.ResourceType.PATENT,
                association.getPatentId());
        ProductPatentReviewState current = knownState(association.getReviewState());
        if (current != ProductPatentReviewState.PENDING_REVIEW) {
            throw new Conflict("Only PENDING_REVIEW associations can receive a review decision.", "INVALID_REVIEW_TRANSITION");
        }
        ProductPatentReviewState decision = ProductPatentReviewState.valueOf(request.decision());
        AssociationResponse before = response(association);
        association.decide(decision);
        associations.flush();
        AssociationResponse after = response(association);
        audit.write(actor, "PRODUCT_PATENT", id, "PRODUCT_PATENT_ASSOCIATION_DECIDED", before, after);
        return after;
    }

    private PageRequest pageRequest(int page, int size) {
        return PageRequest.of(page, size,
                Sort.by(Sort.Order.desc("createdAt"), Sort.Order.desc("productPatentId")));
    }

    private AssociationPageResponse page(Page<ProductPatentAssociation> result) {
        return new AssociationPageResponse(responses(result.getContent()), result.getNumber(), result.getSize(),
                result.getTotalElements(), result.getTotalPages(), AssociationDisclaimer.TEXT);
    }

    private AssociationResponse response(ProductPatentAssociation association) {
        return responses(List.of(association)).getFirst();
    }

    private List<AssociationResponse> responses(Collection<ProductPatentAssociation> rows) {
        if (rows.isEmpty()) return List.of();
        List<Long> productIds = rows.stream().map(ProductPatentAssociation::getProductId).distinct().toList();
        List<Long> patentIds = rows.stream().map(ProductPatentAssociation::getPatentId).distinct().toList();
        List<Long> sourceIds = rows.stream().map(ProductPatentAssociation::getSourceReferenceId)
                .filter(java.util.Objects::nonNull).distinct().toList();
        List<Long> actorIds = rows.stream().map(ProductPatentAssociation::getCreatedByUserId).distinct().toList();
        Map<Long, Product> productMap = products.findAllById(productIds).stream()
                .collect(Collectors.toMap(Product::getProductId, product -> product));
        Map<Long, PatentRecord> patentMap = patents.findAllById(patentIds).stream()
                .collect(Collectors.toMap(PatentRecord::getPatentId, patent -> patent));
        List<Long> jurisdictionIds = patentMap.values().stream().map(PatentRecord::getJurisdictionId).distinct().toList();
        Map<Long, String> jurisdictionCodes = jurisdictions.findAllById(jurisdictionIds).stream()
                .collect(Collectors.toMap(Jurisdiction::getJurisdictionId, Jurisdiction::getCode));
        Map<Long, SourceReference> sourceMap = sources.findAllById(sourceIds).stream()
                .collect(Collectors.toMap(SourceReference::getSourceReferenceId, source -> source));
        Map<Long, String> actorNames = users.findAllById(actorIds).stream()
                .collect(Collectors.toMap(AppUser::getUserId, AppUser::getDisplayName));

        return rows.stream().map(association -> {
            Product product = productMap.get(association.getProductId());
            PatentRecord patent = patentMap.get(association.getPatentId());
            if (product == null || patent == null) {
                throw new IllegalStateException("Association is missing a referenced product or patent record.");
            }
            ProductPatentReviewState reviewState = knownState(association.getReviewState());
            SourceReference source = association.getSourceReferenceId() == null
                    ? null : sourceMap.get(association.getSourceReferenceId());
            SourceReferenceSummary sourceSummary = source == null ? null : new SourceReferenceSummary(
                    source.getSourceReferenceId(), source.getSourceName(), source.getSourceType(),
                    source.getCitation(), source.getUri());
            return new AssociationResponse(association.getProductPatentId(), product.getProductId(),
                    product.getProductCode(), product.getName(), product.getStatus(), product.getIngredient(),
                    product.getStrength(), product.getDosageForm(), product.getRoute(), product.getDevelopmentCode(),
                    patent.getPatentId(), jurisdictionCodes.get(patent.getJurisdictionId()), patent.getRecordKind(),
                    patent.getNormalizedIdentifier(), patent.getIdentifierDisplay(), patent.getTitle(),
                    patent.getApplicant(), patent.getOwner(), patent.getFilingDate(), patent.getPublicationDate(),
                    patent.getGrantDate(), patent.isArchived(), association.getAssociationType(), association.getRationale(),
                    reviewState.name(), sourceSummary, association.getCreatedByUserId(),
                    actorNames.get(association.getCreatedByUserId()), association.getCreatedAt(),
                    association.getUpdatedAt(), AssociationDisclaimer.TEXT);
        }).toList();
    }

    private ProductPatentAssociation find(long id) {
        return associations.findById(id).orElseThrow(() -> new NotFound("Product-patent association", id));
    }

    private ProductPatentReviewState knownState(String value) {
        try {
            return ProductPatentReviewState.valueOf(value);
        } catch (IllegalArgumentException | NullPointerException exception) {
            throw new Conflict("The stored association review state is invalid.", "INVALID_REVIEW_TRANSITION");
        }
    }

    private Duplicate duplicateAssociation(long productId, long patentId, String associationType) {
        return new Duplicate("An association already exists for this product, patent, and association type.",
                "DUPLICATE_ASSOCIATION");
    }
}
