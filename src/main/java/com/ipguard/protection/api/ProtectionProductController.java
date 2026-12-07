package com.ipguard.protection.api;

import com.ipguard.protection.api.ProtectionApiModels.ProtectionProductRequest;
import com.ipguard.protection.api.ProtectionApiModels.ProtectionProductResponse;
import com.ipguard.protection.service.ProtectionRecordService;
import com.ipguard.product.api.ProductApiModels.PageResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.net.URI;

@RestController
public class ProtectionProductController {
    private final ProtectionRecordService protections;

    public ProtectionProductController(ProtectionRecordService protections) { this.protections = protections; }

    @PostMapping("/api/protection-records/{recordId}/products/{productId}")
    public ResponseEntity<ProtectionProductResponse> add(@PathVariable @Min(1) long recordId,
            @PathVariable @Min(1) long productId, @Valid @RequestBody ProtectionProductRequest request,
            Authentication authentication) {
        ProtectionProductResponse response = protections.addProduct(recordId, productId, request, authentication);
        return ResponseEntity.created(URI.create("/api/protection-records/" + recordId + "/products/" + productId))
                .body(response);
    }

    @GetMapping("/api/protection-records/{recordId}/products")
    public PageResponse<ProtectionProductResponse> listForRecord(@PathVariable @Min(1) long recordId,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size, Authentication authentication) {
        return protections.listProducts(recordId, page, size, authentication);
    }

    @GetMapping("/api/products/{productId}/protection-records")
    public PageResponse<ProtectionProductResponse> listForProduct(@PathVariable @Min(1) long productId,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size, Authentication authentication) {
        return protections.listForProduct(productId, page, size, authentication);
    }

    @GetMapping("/api/protection-records/{recordId}/products/{productId}")
    public ProtectionProductResponse get(@PathVariable @Min(1) long recordId,
            @PathVariable @Min(1) long productId, Authentication authentication) {
        return protections.getProduct(recordId, productId, authentication);
    }

    @PutMapping("/api/protection-records/{recordId}/products/{productId}")
    public ProtectionProductResponse update(@PathVariable @Min(1) long recordId,
            @PathVariable @Min(1) long productId, @Valid @RequestBody ProtectionProductRequest request,
            Authentication authentication) {
        return protections.updateProduct(recordId, productId, request, authentication);
    }

    @DeleteMapping("/api/protection-records/{recordId}/products/{productId}")
    public ResponseEntity<Void> remove(@PathVariable @Min(1) long recordId,
            @PathVariable @Min(1) long productId, Authentication authentication) {
        protections.removeProduct(recordId, productId, authentication);
        return ResponseEntity.noContent().build();
    }
}
