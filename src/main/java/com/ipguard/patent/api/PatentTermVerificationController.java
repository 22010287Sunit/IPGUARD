package com.ipguard.patent.api;

import com.ipguard.patent.api.PatentTermObservationModels.DecisionRequest;
import com.ipguard.patent.api.PatentTermObservationModels.Response;
import com.ipguard.patent.service.PatentTermObservationService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/verify/patent-term-observations")
public class PatentTermVerificationController {
    private final PatentTermObservationService observations;
    public PatentTermVerificationController(PatentTermObservationService observations){this.observations=observations;}
    @PostMapping("/{id}/submit") public Response submit(@PathVariable @Min(1) long id,Authentication auth){return observations.submit(id,auth);}
    @PostMapping("/{id}/decision") public Response decide(@PathVariable @Min(1) long id,@Valid @RequestBody DecisionRequest request,Authentication auth){return observations.decide(id,request.decision(),auth);}
}
