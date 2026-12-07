package com.ipguard.patent.api;

import com.ipguard.patent.api.PatentApiModels.CreateStatusObservationRequest;
import com.ipguard.patent.api.PatentApiModels.CurrentStatusResponse;
import com.ipguard.patent.api.PatentApiModels.StatusObservationView;
import com.ipguard.patent.service.PatentStatusObservationService;
import com.ipguard.product.api.ProductApiModels.PageResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.net.URI;

@RestController
@RequestMapping("/api/patents/{patentId}")
public class PatentStatusObservationController {
    private final PatentStatusObservationService observations;
    public PatentStatusObservationController(PatentStatusObservationService observations) { this.observations = observations; }

    @PostMapping("/status-observations")
    public ResponseEntity<StatusObservationView> create(@PathVariable @Min(1) long patentId,
            @Valid @RequestBody CreateStatusObservationRequest request, Authentication authentication) {
        StatusObservationView response = observations.create(patentId, request, authentication);
        return ResponseEntity.created(URI.create("/api/patents/" + patentId + "/status-observations/" + response.id()))
                .body(response);
    }

    @GetMapping("/status-observations")
    public PageResponse<StatusObservationView> history(@PathVariable @Min(1) long patentId,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size, Authentication authentication) {
        return observations.history(patentId, page, size, authentication);
    }

    @GetMapping("/current-status")
    public CurrentStatusResponse currentStatus(@PathVariable @Min(1) long patentId,
            @RequestParam(required = false) String minState, Authentication authentication) {
        return observations.currentStatus(patentId, minState, authentication);
    }
}
