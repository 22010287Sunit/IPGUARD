package com.ipguard.protection.api;

import com.ipguard.protection.api.ProtectionApiModels.CreateProtectionObservationRequest;
import com.ipguard.protection.api.ProtectionApiModels.CurrentProtectionObservationResponse;
import com.ipguard.protection.api.ProtectionApiModels.ProtectionObservationResponse;
import com.ipguard.protection.service.ProtectionObservationService;
import com.ipguard.product.api.ProductApiModels.PageResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.net.URI;

@RestController
@RequestMapping("/api/protection-records/{recordId}/observations")
public class ProtectionObservationController {
    private final ProtectionObservationService observations;

    public ProtectionObservationController(ProtectionObservationService observations) { this.observations = observations; }

    @PostMapping
    public ResponseEntity<ProtectionObservationResponse> create(@PathVariable @Min(1) long recordId,
            @Valid @RequestBody CreateProtectionObservationRequest request, Authentication authentication) {
        ProtectionObservationResponse response = observations.create(recordId, request, authentication);
        return ResponseEntity.created(URI.create("/api/protection-records/" + recordId + "/observations/" + response.id()))
                .body(response);
    }

    @GetMapping
    public PageResponse<ProtectionObservationResponse> history(@PathVariable @Min(1) long recordId,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size, Authentication authentication) {
        return observations.history(recordId, page, size, authentication);
    }

    @GetMapping("/current")
    public CurrentProtectionObservationResponse current(@PathVariable @Min(1) long recordId,
            @RequestParam(defaultValue = "VERIFIED") String threshold, Authentication authentication) {
        return observations.current(recordId, threshold, authentication);
    }
}
