package com.ipguard.patent.api;

import com.ipguard.patent.api.PatentTermObservationModels.*;
import com.ipguard.patent.service.PatentTermObservationService;
import com.ipguard.product.api.ProductApiModels.PageResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import java.net.URI;

@RestController
@RequestMapping("/api/patents/{patentId}/term-observations")
public class PatentTermObservationController {
    private final PatentTermObservationService observations;
    public PatentTermObservationController(PatentTermObservationService observations){this.observations=observations;}
    @PostMapping public ResponseEntity<Response> create(@PathVariable @Min(1) long patentId,@Valid @RequestBody CreateRequest request,Authentication auth){
        Response result=observations.create(patentId,request,auth);return ResponseEntity.created(URI.create("/api/patents/"+patentId+"/term-observations/"+result.id())).body(result);
    }
    @GetMapping public PageResponse<Response> history(@PathVariable @Min(1) long patentId,@RequestParam(defaultValue="0") @Min(0) int page,
            @RequestParam(defaultValue="20") @Min(1) @Max(100) int size,Authentication auth){return observations.history(patentId,page,size,auth);}
    @GetMapping("/current") public CurrentResponse current(@PathVariable @Min(1) long patentId,@RequestParam(required=false) String minState,Authentication auth){return observations.current(patentId,minState,auth);}
}
