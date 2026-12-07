package com.ipguard.product.api;

import com.ipguard.product.api.ProductPatentAssociationModels.AssociationPageResponse;
import com.ipguard.product.api.ProductPatentAssociationModels.AssociationResponse;
import com.ipguard.product.api.ProductPatentAssociationModels.CreateRequest;
import com.ipguard.product.api.ProductPatentAssociationModels.DecisionRequest;
import com.ipguard.product.api.ProductPatentAssociationModels.UpdateRequest;
import com.ipguard.product.service.ProductPatentAssociationService;
import io.swagger.v3.oas.annotations.Operation;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.net.URI;

@RestController
public class ProductPatentAssociationController {
    private final ProductPatentAssociationService associations;
    public ProductPatentAssociationController(ProductPatentAssociationService associations) {
        this.associations = associations;
    }

    @Operation(summary = "Create a product–patent organizational association")
    @PostMapping("/api/products/{productId}/patents")
    public ResponseEntity<AssociationResponse> create(@PathVariable @Min(1) long productId,
            @Valid @RequestBody CreateRequest request, Authentication authentication) {
        AssociationResponse response = associations.create(productId, request, authentication);
        return ResponseEntity.created(URI.create("/api/product-patent-associations/" + response.id())).body(response);
    }

    @Operation(summary = "List associations for a product")
    @GetMapping("/api/products/{productId}/patents")
    public AssociationPageResponse listForProduct(@PathVariable @Min(1) long productId,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size,
            @RequestParam(defaultValue = "false") boolean includeArchived,
            Authentication authentication) {
        return associations.listForProduct(productId, page, size, includeArchived, authentication);
    }

    @Operation(summary = "List associations for a patent")
    @GetMapping("/api/patents/{patentId}/products")
    public AssociationPageResponse listForPatent(@PathVariable @Min(1) long patentId,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size,
            @RequestParam(defaultValue = "false") boolean includeArchived,
            Authentication authentication) {
        return associations.listForPatent(patentId, page, size, includeArchived, authentication);
    }

    @Operation(summary = "Get a product–patent association")
    @GetMapping("/api/product-patent-associations/{id}")
    public AssociationResponse get(@PathVariable @Min(1) long id,
            @RequestParam(defaultValue = "false") boolean includeArchived, Authentication authentication) {
        return associations.get(id, includeArchived, authentication);
    }

    @Operation(summary = "Update the rationale or source for an association")
    @PutMapping("/api/product-patent-associations/{id}")
    public AssociationResponse update(@PathVariable @Min(1) long id,
            @Valid @RequestBody UpdateRequest request, Authentication authentication) {
        return associations.update(id, request, authentication);
    }

    @Operation(summary = "Record an association review decision")
    @PostMapping("/api/verify/product-patent-associations/{id}/decision")
    public AssociationResponse decide(@PathVariable @Min(1) long id,
            @Valid @RequestBody DecisionRequest request, Authentication authentication) {
        return associations.decide(id, request, authentication);
    }
}
