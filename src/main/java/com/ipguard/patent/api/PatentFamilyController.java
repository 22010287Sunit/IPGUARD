package com.ipguard.patent.api;

import com.ipguard.patent.api.PatentFamilyModels.AddFamilyMemberRequest;
import com.ipguard.patent.api.PatentFamilyModels.CreateFamilyRequest;
import com.ipguard.patent.api.PatentFamilyModels.FamilyMembershipResponse;
import com.ipguard.patent.api.PatentFamilyModels.FamilyReviewDecisionRequest;
import com.ipguard.patent.api.PatentFamilyModels.PatentFamilyResponse;
import com.ipguard.patent.service.PatentFamilyService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.net.URI;

@RestController
@RequestMapping("/api/patent-families")
public class PatentFamilyController {
    private final PatentFamilyService families;

    public PatentFamilyController(PatentFamilyService families) {
        this.families = families;
    }

    @PostMapping
    public ResponseEntity<PatentFamilyResponse> create(@Valid @RequestBody CreateFamilyRequest request,
                                                       Authentication authentication) {
        PatentFamilyResponse response = families.create(request, authentication);
        return ResponseEntity.created(URI.create("/api/patent-families/" + response.familyId())).body(response);
    }

    @PostMapping("/{familyId}/members")
    public ResponseEntity<FamilyMembershipResponse> addMember(@PathVariable @Positive long familyId,
            @Valid @RequestBody AddFamilyMemberRequest request, Authentication authentication) {
        FamilyMembershipResponse response = families.addMember(familyId, request, authentication);
        return ResponseEntity.created(URI.create("/api/patent-families/" + familyId + "/members/" + request.patentId()))
                .body(response);
    }

    @PostMapping("/{familyId}/members/{patentId}/decision")
    public FamilyMembershipResponse decide(@PathVariable @Positive long familyId,
            @PathVariable @Positive long patentId, @Valid @RequestBody FamilyReviewDecisionRequest request,
            Authentication authentication) {
        return families.decide(familyId, patentId, request.decision(), authentication);
    }
}
