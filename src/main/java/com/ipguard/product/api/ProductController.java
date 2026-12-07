package com.ipguard.product.api;

import com.ipguard.product.api.ProductApiModels.PageResponse;
import com.ipguard.product.api.ProductApiModels.ProductRequest;
import com.ipguard.product.api.ProductApiModels.ProductResponse;
import com.ipguard.product.service.ProductService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.net.URI;

@RestController
@RequestMapping("/api/products")
public class ProductController {
    private final ProductService products;
    public ProductController(ProductService products) { this.products = products; }

    @PostMapping
    public ResponseEntity<ProductResponse> create(@Valid @RequestBody ProductRequest request, Authentication auth) {
        ProductResponse response = products.create(request, auth);
        return ResponseEntity.created(URI.create("/api/products/" + response.id())).body(response);
    }

    @GetMapping
    public PageResponse<ProductResponse> list(@RequestParam(defaultValue = "0") @Min(0) int page,
                                               @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size,
                                               @RequestParam(required = false) String search,
                                               @RequestParam(defaultValue = "false") boolean includeArchived,
                                               Authentication auth) {
        return products.list(page, size, search, includeArchived, auth);
    }

    @GetMapping("/{id}")
    public ProductResponse get(@PathVariable @Min(1) long id, Authentication auth) {
        return products.get(id, auth);
    }

    @PutMapping("/{id}")
    public ProductResponse update(@PathVariable @Min(1) long id, @Valid @RequestBody ProductRequest request,
                                  Authentication auth) {
        return products.update(id, request, auth);
    }

    @PostMapping("/{id}/archive")
    public ProductResponse archive(@PathVariable @Min(1) long id, Authentication auth) {
        return products.archive(id, auth);
    }
}
