package com.ipguard.patent.api;

import com.ipguard.patent.api.PatentRelationshipModels.*;
import com.ipguard.patent.service.PatentRelationshipService;
import com.ipguard.product.api.ProductApiModels.PageResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import java.net.URI;

@RestController
@RequestMapping("/api/patent-relationships")
public class PatentRelationshipController {
    private final PatentRelationshipService relationships;
    public PatentRelationshipController(PatentRelationshipService relationships){this.relationships=relationships;}

    @PostMapping
    public ResponseEntity<Response> create(@Valid @RequestBody CreateRequest request,Authentication auth){
        Response result=relationships.create(request,auth);
        return ResponseEntity.created(URI.create("/api/patent-relationships/"+result.id())).body(result);
    }
    @GetMapping
    public PageResponse<Response> list(@RequestParam @Min(1) long patentId,
            @RequestParam(defaultValue="EITHER") String direction,@RequestParam(defaultValue="0") @Min(0) int page,
            @RequestParam(defaultValue="20") @Min(1) @Max(100) int size,Authentication auth){
        return relationships.list(patentId,direction,page,size,auth);
    }
    @GetMapping("/{id}")
    public Response get(@PathVariable @Min(1) long id,Authentication auth){return relationships.get(id,auth);}
    @PutMapping("/{id}")
    public Response update(@PathVariable @Min(1) long id,@Valid @RequestBody UpdateRequest request,Authentication auth){return relationships.update(id,request,auth);}
    @PostMapping("/{id}/decision")
    public Response review(@PathVariable @Min(1) long id,@Valid @RequestBody DecisionRequest request,Authentication auth){return relationships.review(id,request.decision(),auth);}
    @PostMapping("/{id}/resubmit")
    public Response resubmit(@PathVariable @Min(1) long id,Authentication auth){return relationships.resubmit(id,auth);}
}
