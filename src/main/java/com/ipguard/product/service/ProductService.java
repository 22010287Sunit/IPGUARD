package com.ipguard.product.service;

import com.ipguard.domain.product.Product;
import com.ipguard.product.api.ProductApiModels.PageResponse;
import com.ipguard.product.api.ProductApiModels.ProductRequest;
import com.ipguard.product.api.ProductApiModels.ProductResponse;
import com.ipguard.product.api.ProductApiMapper;
import com.ipguard.repository.product.ProductRepository;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import static com.ipguard.product.service.ProductApiExceptions.*;

@Service
public class ProductService {
    private final ProductRepository products;
    private final GlobalPermissionAuthorizer authorizer;
    private final AuditEventWriter audit;

    public ProductService(ProductRepository products, GlobalPermissionAuthorizer authorizer, AuditEventWriter audit) {
        this.products = products;
        this.authorizer = authorizer;
        this.audit = audit;
    }

    @Transactional
    public ProductResponse create(ProductRequest request, Authentication authentication) {
        long actor = authorizer.requireGlobal(authentication, "CREATE_EDIT");
        String code = request.productCode().trim();
        if (products.existsByProductCode(code)) throw new Duplicate("A product with product_code '" + code + "' already exists.");
        Product product = products.saveAndFlush(new Product(code, request.name().trim(), clean(request.ingredient()),
                clean(request.strength()), clean(request.dosageForm()), clean(request.route()),
                clean(request.developmentCode()), actor));
        ProductResponse response = ProductApiMapper.response(product);
        audit.write(actor, "product", product.getProductId(), "PRODUCT_CREATED", null, response);
        return response;
    }

    @Transactional(readOnly = true)
    public PageResponse<ProductResponse> list(int page, int size, String search, boolean includeArchived,
                                               Authentication authentication) {
        authorizer.requireGlobal(authentication, "READ");
        Page<Product> result = products.search(clean(search), includeArchived,
                PageRequest.of(page, size, Sort.by("name").ascending().and(Sort.by("productId").ascending())));
        return new PageResponse<>(result.map(ProductApiMapper::response).getContent(), result.getNumber(),
                result.getSize(), result.getTotalElements(), result.getTotalPages());
    }

    @Transactional(readOnly = true)
    public ProductResponse get(long id, Authentication authentication) {
        authorizer.requireResource(authentication, "READ", GlobalPermissionAuthorizer.ResourceType.PRODUCT, id);
        return ProductApiMapper.response(products.findById(id).orElseThrow(() -> new NotFound("Product", id)));
    }

    @Transactional
    public ProductResponse update(long id, ProductRequest request, Authentication authentication) {
        long actor = authorizer.requireResource(authentication, "CREATE_EDIT", GlobalPermissionAuthorizer.ResourceType.PRODUCT, id);
        Product product = products.findById(id).orElseThrow(() -> new NotFound("Product", id));
        ProductResponse before = ProductApiMapper.response(product);
        String code = request.productCode().trim();
        if (products.existsWithCodeExcludingId(code, id)) throw new Duplicate("A product with product_code '" + code + "' already exists.");
        product.update(code, request.name().trim(), clean(request.ingredient()), clean(request.strength()),
                clean(request.dosageForm()), clean(request.route()), clean(request.developmentCode()));
        products.flush();
        ProductResponse after = ProductApiMapper.response(product);
        audit.write(actor, "product", id, "PRODUCT_UPDATED", before, after);
        return after;
    }

    @Transactional
    public ProductResponse archive(long id, Authentication authentication) {
        long actor = authorizer.requireResource(authentication, "CREATE_EDIT", GlobalPermissionAuthorizer.ResourceType.PRODUCT, id);
        Product product = products.findById(id).orElseThrow(() -> new NotFound("Product", id));
        ProductResponse before = ProductApiMapper.response(product);
        product.archive();
        products.flush();
        ProductResponse after = ProductApiMapper.response(product);
        audit.write(actor, "product", id, "PRODUCT_ARCHIVED", before, after);
        return after;
    }

    private String clean(String value) { return value == null || value.isBlank() ? null : value.trim(); }
}
