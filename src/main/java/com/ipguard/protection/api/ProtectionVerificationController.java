package com.ipguard.protection.api;

import com.ipguard.protection.api.ProtectionApiModels.ProtectionObservationResponse;
import com.ipguard.patent.api.PatentApiModels.VerificationDecisionRequest;
import com.ipguard.protection.service.ProtectionObservationService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/verify/protection-observations")
public class ProtectionVerificationController {
    private final ProtectionObservationService observations;

    public ProtectionVerificationController(ProtectionObservationService observations) {
        this.observations = observations;
    }

    @GetMapping("/{id}")
    public ProtectionObservationResponse get(@PathVariable @Min(1) long id, Authentication authentication) {
        return observations.get(id, authentication);
    }

    @PostMapping("/{id}/submit")
    public ProtectionObservationResponse submit(@PathVariable @Min(1) long id, Authentication authentication) {
        return observations.submit(id, authentication);
    }

    @PostMapping("/{id}/decision")
    public ProtectionObservationResponse decide(@PathVariable @Min(1) long id,
            @Valid @RequestBody VerificationDecisionRequest request, Authentication authentication) {
        return observations.decide(id, request.decision(), authentication);
    }
}
