package com.ipguard.patent.api;

import com.ipguard.patent.api.PatentApiModels.StatusObservationView;
import com.ipguard.patent.api.PatentApiModels.VerificationDecisionRequest;
import com.ipguard.patent.service.PatentStatusObservationService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/verify/status-observations")
public class StatusVerificationController {
    private final PatentStatusObservationService observations;
    public StatusVerificationController(PatentStatusObservationService observations) { this.observations = observations; }

    @PostMapping("/{id}/submit")
    public StatusObservationView submit(@PathVariable @Min(1) long id, Authentication authentication) {
        return observations.submit(id, authentication);
    }

    @PostMapping("/{id}/decision")
    public StatusObservationView decide(@PathVariable @Min(1) long id,
            @Valid @RequestBody VerificationDecisionRequest request, Authentication authentication) {
        return observations.decide(id, request.decision(), authentication);
    }
}
