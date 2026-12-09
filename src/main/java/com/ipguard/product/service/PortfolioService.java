package com.ipguard.product.service;

import com.ipguard.domain.product.Portfolio;
import com.ipguard.domain.patent.PatentRecord;
import com.ipguard.domain.patent.Jurisdiction;
import com.ipguard.product.api.ProductApiMapper;
import com.ipguard.product.api.ProductApiModels.PageResponse;
import com.ipguard.product.api.ProductApiModels.PortfolioRequest;
import com.ipguard.product.api.ProductApiModels.PortfolioResponse;
import com.ipguard.product.api.ProductApiModels.ProductSummary;
import com.ipguard.product.api.ProductApiModels.PatentSummary;
import com.ipguard.repository.patent.PatentRecordRepository;
import com.ipguard.repository.patent.JurisdictionRepository;
import com.ipguard.repository.product.PortfolioProductLink;
import com.ipguard.repository.product.PortfolioProductRepository;
import com.ipguard.repository.product.PortfolioRepository;
import com.ipguard.repository.product.ProductRepository;
import com.ipguard.repository.product.PortfolioPatentLink;
import com.ipguard.repository.product.PortfolioPatentRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import static com.ipguard.product.service.ProductApiExceptions.*;

@Service
public class PortfolioService {
    private final PortfolioRepository portfolios;
    private final ProductRepository products;
    private final PortfolioProductRepository memberships;
    private final PortfolioPatentRepository patentMemberships;
    private final PatentRecordRepository patents;
    private final JurisdictionRepository jurisdictions;
    private final GlobalPermissionAuthorizer authorizer;
    private final AuditEventWriter audit;

    public PortfolioService(PortfolioRepository portfolios, ProductRepository products,
                            PortfolioProductRepository memberships, GlobalPermissionAuthorizer authorizer,
                            AuditEventWriter audit, PortfolioPatentRepository patentMemberships,
                            PatentRecordRepository patents, JurisdictionRepository jurisdictions) {
        this.portfolios = portfolios;
        this.products = products;
        this.memberships = memberships;
        this.patentMemberships = patentMemberships;
        this.patents = patents;
        this.jurisdictions = jurisdictions;
        this.authorizer = authorizer;
        this.audit = audit;
    }

    @Transactional
    public PortfolioResponse create(PortfolioRequest request, Authentication authentication) {
        long actor = authorizer.requireGlobal(authentication, "CREATE_EDIT");
        String name = request.name().trim();
        if (portfolios.existsByName(name)) throw new Duplicate("A portfolio named '" + name + "' already exists.");
        Portfolio portfolio = portfolios.saveAndFlush(new Portfolio(name, clean(request.description()), actor));
        PortfolioResponse response = response(portfolio, List.of(), List.of());
        audit.write(actor, "portfolio", portfolio.getPortfolioId(), "PORTFOLIO_CREATED", null, response);
        return response;
    }

    @Transactional(readOnly = true)
    public PageResponse<PortfolioResponse> list(int page, int size, String search, boolean includeArchived,
                                                 Authentication authentication) {
        var scope = authorizer.readScope(authentication);
        Page<Portfolio> result = portfolios.searchAuthorized(clean(search), includeArchived, scope.global(), scope.userId(),
                PageRequest.of(page, size));
        List<PortfolioResponse> content = withProducts(result.getContent());
        return new PageResponse<>(content, result.getNumber(), result.getSize(),
                result.getTotalElements(), result.getTotalPages());
    }

    @Transactional(readOnly = true)
    public PortfolioResponse get(long id, Authentication authentication) {
        authorizer.requireResource(authentication, "READ", GlobalPermissionAuthorizer.ResourceType.PORTFOLIO, id);
        return withProducts(List.of(find(id))).getFirst();
    }

    @Transactional
    public PortfolioResponse archive(long id, Authentication authentication) {
        long actor = authorizer.requireResource(authentication, "CREATE_EDIT", GlobalPermissionAuthorizer.ResourceType.PORTFOLIO, id);
        Portfolio portfolio = find(id);
        PortfolioResponse before = withProducts(List.of(portfolio)).getFirst();
        portfolio.archive();
        portfolios.flush();
        PortfolioResponse after = withProducts(List.of(portfolio)).getFirst();
        audit.write(actor, "portfolio", id, "PORTFOLIO_ARCHIVED", before, after);
        return after;
    }

    @Transactional
    public PortfolioResponse assignProduct(long portfolioId, long productId, Authentication authentication) {
        long actor = authorizer.requirePortfolio(authentication, "CREATE_EDIT", portfolioId);
        authorizer.requireResource(authentication, "CREATE_EDIT", GlobalPermissionAuthorizer.ResourceType.PRODUCT, productId);
        Portfolio portfolio = find(portfolioId);
        if (!"ACTIVE".equals(portfolio.getStatus())) throw new Duplicate("Archived portfolios cannot accept products.");
        var product = products.findById(productId).orElseThrow(() -> new NotFound("Product", productId));
        if (!"ACTIVE".equals(product.getStatus())) throw new Duplicate("Archived products cannot be assigned to portfolios.");

        if (!memberships.existsByPortfolioIdAndProductId(portfolioId, productId)) {
            memberships.saveAndFlush(new PortfolioProductLink(portfolioId, productId, actor));
            audit.write(actor, "portfolio_product", portfolioId, "PRODUCT_ASSIGNED_TO_PORTFOLIO", null,
                    Map.of("portfolioId", portfolioId, "productId", productId));
        }
        return withProducts(List.of(portfolio)).getFirst();
    }

    @Transactional
    public void removeProduct(long portfolioId, long productId, Authentication authentication) {
        long actor = authorizer.requirePortfolio(authentication, "CREATE_EDIT", portfolioId);
        find(portfolioId);
        if (memberships.existsByPortfolioIdAndProductId(portfolioId, productId)) {
            memberships.deleteByPortfolioIdAndProductId(portfolioId, productId);
            memberships.flush();
            audit.write(actor, "portfolio_product", portfolioId, "PRODUCT_REMOVED_FROM_PORTFOLIO",
                    Map.of("portfolioId", portfolioId, "productId", productId), null);
        }
    }

    @Transactional
    public PortfolioResponse assignPatent(long portfolioId, long patentId, Authentication authentication) {
        long actor = authorizer.requirePortfolio(authentication, "CREATE_EDIT", portfolioId);
        authorizer.requireResource(authentication, "CREATE_EDIT", GlobalPermissionAuthorizer.ResourceType.PATENT, patentId);
        Portfolio portfolio = find(portfolioId);
        if (!"ACTIVE".equals(portfolio.getStatus())) throw new Duplicate("Archived portfolios cannot accept patents.");
        var patent = patents.findById(patentId).orElseThrow(() -> new NotFound("Patent record", patentId));
        if (patent.isArchived()) throw new Duplicate("Archived patents cannot be assigned to portfolios.");
        if (!patentMemberships.existsByPortfolioIdAndPatentId(portfolioId, patentId)) {
            patentMemberships.saveAndFlush(new PortfolioPatentLink(portfolioId, patentId, actor));
            audit.write(actor, "portfolio_patent", portfolioId, "PATENT_ASSIGNED_TO_PORTFOLIO", null,
                    Map.of("portfolioId", portfolioId, "patentId", patentId));
        }
        return withProducts(List.of(portfolio)).getFirst();
    }

    @Transactional
    public void removePatent(long portfolioId, long patentId, Authentication authentication) {
        long actor = authorizer.requirePortfolio(authentication, "CREATE_EDIT", portfolioId);
        authorizer.requireResource(authentication, "CREATE_EDIT", GlobalPermissionAuthorizer.ResourceType.PATENT, patentId);
        find(portfolioId);
        if (patentMemberships.existsByPortfolioIdAndPatentId(portfolioId, patentId)) {
            patentMemberships.deleteByPortfolioIdAndPatentId(portfolioId, patentId);
            patentMemberships.flush();
            audit.write(actor, "portfolio_patent", portfolioId, "PATENT_REMOVED_FROM_PORTFOLIO",
                    Map.of("portfolioId", portfolioId, "patentId", patentId), null);
        }
    }

    private Portfolio find(long id) {
        return portfolios.findById(id).orElseThrow(() -> new NotFound("Portfolio", id));
    }

    private List<PortfolioResponse> withProducts(List<Portfolio> portfolioRows) {
        if (portfolioRows.isEmpty()) return List.of();
        List<Long> ids = portfolioRows.stream().map(Portfolio::getPortfolioId).toList();
        List<PortfolioProductLink> links = memberships.findByPortfolioIdIn(ids);
        Map<Long, List<Long>> idsByPortfolio = new HashMap<>();
        links.forEach(link -> idsByPortfolio.computeIfAbsent(link.getPortfolioId(), ignored -> new ArrayList<>())
                .add(link.getProductId()));
        var productById = products.findAllById(links.stream().map(PortfolioProductLink::getProductId).distinct().toList())
                .stream().collect(Collectors.toMap(p -> p.getProductId(), p -> p));
        Map<Long, List<ProductSummary>> productsByPortfolio = new HashMap<>();
        idsByPortfolio.forEach((portfolioId, productIds) -> productsByPortfolio.put(portfolioId,
                productIds.stream().map(productById::get).filter(java.util.Objects::nonNull)
                        .map(ProductApiMapper::summary).sorted(Comparator.comparing(ProductSummary::id)).toList()));
        List<PortfolioPatentLink> patentLinks = patentMemberships.findByPortfolioIdIn(ids);
        Map<Long, List<Long>> patentIdsByPortfolio = new HashMap<>();
        patentLinks.forEach(link -> patentIdsByPortfolio.computeIfAbsent(link.getPortfolioId(), ignored -> new ArrayList<>())
                .add(link.getPatentId()));
        Map<Long, PatentRecord> patentById = patents.findAllById(patentLinks.stream()
                .map(PortfolioPatentLink::getPatentId).distinct().toList()).stream()
                .collect(Collectors.toMap(PatentRecord::getPatentId, patent -> patent));
        Map<Long, String> jurisdictionCodes = jurisdictions.findAllById(patentById.values().stream()
                .map(PatentRecord::getJurisdictionId).distinct().toList()).stream()
                .collect(Collectors.toMap(Jurisdiction::getJurisdictionId, Jurisdiction::getCode));
        Map<Long, List<PatentSummary>> patentsByPortfolio = new HashMap<>();
        patentIdsByPortfolio.forEach((portfolioId, patentIds) -> patentsByPortfolio.put(portfolioId,
                patentIds.stream().map(patentById::get).filter(java.util.Objects::nonNull)
                        .map(p -> new PatentSummary(p.getPatentId(), jurisdictionCodes.get(p.getJurisdictionId()),
                                p.getRecordKind(), p.getIdentifierDisplay(), p.getTitle(), p.isArchived()))
                        .sorted(Comparator.comparing(PatentSummary::id)).toList()));
        return portfolioRows.stream().map(p -> response(p,
                        productsByPortfolio.getOrDefault(p.getPortfolioId(), List.of()),
                        patentsByPortfolio.getOrDefault(p.getPortfolioId(), List.of())))
                .toList();
    }

    private PortfolioResponse response(Portfolio portfolio, List<ProductSummary> productSummaries) {
        return response(portfolio, productSummaries, List.of());
    }

    private PortfolioResponse response(Portfolio portfolio, List<ProductSummary> productSummaries, List<PatentSummary> patentSummaries) {
        return ProductApiMapper.response(portfolio, productSummaries, patentSummaries);
    }

    private String clean(String value) { return value == null || value.isBlank() ? null : value.trim(); }
}
