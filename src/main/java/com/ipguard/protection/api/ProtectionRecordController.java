package com.ipguard.protection.api;

import com.ipguard.protection.api.ProtectionApiModels.ProtectionRecordRequest;
import com.ipguard.protection.api.ProtectionApiModels.ProtectionRecordResponse;
import com.ipguard.protection.service.ProtectionRecordService;
import com.ipguard.product.api.ProductApiModels.PageResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.net.URI;
import java.time.LocalDate;

@RestController
@RequestMapping("/api/protection-records")
public class ProtectionRecordController {
    private final ProtectionRecordService protections;

    public ProtectionRecordController(ProtectionRecordService protections) { this.protections = protections; }

    @PostMapping
    public ResponseEntity<ProtectionRecordResponse> create(@Valid @RequestBody ProtectionRecordRequest request,
                                                             Authentication authentication) {
        ProtectionRecordResponse response = protections.create(request, authentication);
        return ResponseEntity.created(URI.create("/api/protection-records/" + response.id())).body(response);
    }

    @GetMapping
    public PageResponse<ProtectionRecordResponse> list(
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size,
            @RequestParam(required = false) @Size(max = 20) String jurisdictionCode,
            @RequestParam(required = false) @Size(max = 50) String protectionTypeCode,
            @RequestParam(required = false) @Min(1) Long productId,
            @RequestParam(required = false) @Size(max = 100) String status,
            @RequestParam(required = false) LocalDate dateFrom,
            @RequestParam(required = false) LocalDate dateTo,
            @RequestParam(defaultValue = "false") boolean includeArchived,
            Authentication authentication) {
        return protections.list(page, size, jurisdictionCode, protectionTypeCode, productId, status,
                dateFrom, dateTo, includeArchived, authentication);
    }

    @GetMapping("/{id}")
    public ProtectionRecordResponse get(@PathVariable @Min(1) long id, Authentication authentication) {
        return protections.get(id, authentication);
    }

    @PutMapping("/{id}")
    public ProtectionRecordResponse update(@PathVariable @Min(1) long id,
            @Valid @RequestBody ProtectionRecordRequest request, Authentication authentication) {
        return protections.update(id, request, authentication);
    }

    @PostMapping("/{id}/archive")
    public ProtectionRecordResponse archive(@PathVariable @Min(1) long id, Authentication authentication) {
        return protections.archive(id, authentication);
    }
}
