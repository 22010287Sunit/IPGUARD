package com.ipguard.matter.api;

import com.ipguard.matter.api.MatterApiModels.*;
import com.ipguard.matter.service.MatterService;
import com.ipguard.product.api.ProductApiModels.PageResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.net.URI;
import java.util.List;

@RestController
@RequestMapping("/api/matters")
public class MatterController {
    private final MatterService matters;
    public MatterController(MatterService matters) { this.matters = matters; }

    @PostMapping
    public ResponseEntity<MatterResponse> create(@Valid @RequestBody CreateMatterRequest request, Authentication auth) {
        MatterResponse response = matters.create(request, auth);
        return ResponseEntity.created(URI.create("/api/matters/" + response.id())).body(response);
    }

    @GetMapping
    public PageResponse<MatterResponse> list(@RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size,
            @RequestParam(required = false) String status,
            @RequestParam(name = "type", required = false) String matterType,
            @RequestParam(required = false) Long owner,
            Authentication auth) {
        return matters.list(page, size, status, matterType, owner, auth);
    }

    @GetMapping("/owner-options")
    public PageResponse<MatterOwnerOptionResponse> ownerOptions(@RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "50") @Min(1) @Max(100) int size, Authentication auth) {
        return matters.ownerOptions(page, size, auth);
    }

    @GetMapping("/{id}")
    public MatterResponse get(@PathVariable @Min(1) long id, Authentication auth) { return matters.get(id, auth); }

    @PutMapping("/{id}")
    public MatterResponse update(@PathVariable @Min(1) long id, @Valid @RequestBody UpdateMatterRequest request,
                                 Authentication auth) { return matters.update(id, request, auth); }

    @PostMapping("/{id}/transition")
    public MatterResponse transition(@PathVariable @Min(1) long id,
            @Valid @RequestBody TransitionRequest request, Authentication auth) {
        return matters.transition(id, request.status(), auth);
    }

    @PostMapping("/{id}/products/{productId}")
    public ResponseEntity<Void> linkProduct(@PathVariable @Min(1) long id, @PathVariable @Min(1) long productId,
            @RequestBody(required = false) MatterLinkRequest request, Authentication auth) {
        matters.linkProduct(id, productId, request, auth);
        return ResponseEntity.created(URI.create("/api/matters/" + id + "/products/" + productId)).build();
    }

    @GetMapping("/{id}/products")
    public List<ProductLinkResponse> products(@PathVariable @Min(1) long id, Authentication auth) {
        return matters.products(id, auth);
    }

    @PostMapping("/{id}/patents/{patentId}")
    public ResponseEntity<Void> linkPatent(@PathVariable @Min(1) long id, @PathVariable @Min(1) long patentId,
            @RequestBody(required = false) MatterLinkRequest request, Authentication auth) {
        matters.linkPatent(id, patentId, request, auth);
        return ResponseEntity.created(URI.create("/api/matters/" + id + "/patents/" + patentId)).build();
    }

    @GetMapping("/{id}/patents")
    public List<PatentLinkResponse> patents(@PathVariable @Min(1) long id, Authentication auth) {
        return matters.patents(id, auth);
    }

    @PostMapping("/{id}/protections/{protectionId}")
    public ResponseEntity<Void> linkProtection(@PathVariable @Min(1) long id,
            @PathVariable @Min(1) long protectionId, @RequestBody(required = false) MatterLinkRequest request,
            Authentication auth) {
        matters.linkProtection(id, protectionId, request, auth);
        return ResponseEntity.created(URI.create("/api/matters/" + id + "/protections/" + protectionId)).build();
    }

    @GetMapping("/{id}/protections")
    public List<ProtectionLinkResponse> protections(@PathVariable @Min(1) long id, Authentication auth) {
        return matters.protections(id, auth);
    }
}
