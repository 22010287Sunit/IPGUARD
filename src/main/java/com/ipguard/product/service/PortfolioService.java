package com.ipguard.product.service;

import com.ipguard.domain.product.Portfolio;
import com.ipguard.product.api.ProductApiMapper;
import com.ipguard.product.api.ProductApiModels.PageResponse;
import com.ipguard.product.api.ProductApiModels.PortfolioRequest;
import com.ipguard.product.api.ProductApiModels.PortfolioResponse;
import com.ipguard.product.api.ProductApiModels.ProductSummary;
import com.ipguard.repository.product.PortfolioProductLink;
import com.ipguard.repository.product.PortfolioProductRepository;
import com.ipguard.repository.product.PortfolioRepository;
import com.ipguard.repository.product.ProductRepository;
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
    private final GlobalPermissionAuthorizer authorizer;
    private final AuditEventWriter audit;

    public PortfolioService(PortfolioRepository portfolios, ProductRepository products,
                            PortfolioProductRepository memberships, GlobalPermissionAuthorizer authorizer,
                            AuditEventWriter audit) {
        this.portfolios = portfolios;
        this.products = products;
        this.memberships = memberships;
        this.authorizer = authorizer;
        this.audit = audit;
    }

    @Transactional
    public PortfolioResponse create(PortfolioRequest request, Authentication authentication) {
        long actor = authorizer.requireGlobal(authentication, "CREATE_EDIT");
        String name = request.name().trim();
        if (portfolios.existsByName(name)) throw new Duplicate("A portfolio named '" + name + "' already exists.");
        Portfolio portfolio = portfolios.saveAndFlush(new Portfolio(name, clean(request.description()), actor));
        PortfolioResponse response = response(portfolio, List.of());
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
        return portfolioRows.stream().map(p -> response(p, productsByPortfolio.getOrDefault(p.getPortfolioId(), List.of())))
                .toList();
    }

    private PortfolioResponse response(Portfolio portfolio, List<ProductSummary> productSummaries) {
        return ProductApiMapper.response(portfolio, productSummaries);
    }

    private String clean(String value) { return value == null || value.isBlank() ? null : value.trim(); }
}
