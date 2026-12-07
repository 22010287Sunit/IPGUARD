package com.ipguard.patent.api;

import com.ipguard.patent.api.PatentApiModels.CreateSourceReferenceRequest;
import com.ipguard.patent.api.PatentApiModels.SourceReferenceResponse;
import com.ipguard.patent.service.SourceReferenceService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.net.URI;

@RestController
@RequestMapping("/api/source-references")
public class SourceReferenceController {
    private final SourceReferenceService sources;
    public SourceReferenceController(SourceReferenceService sources) { this.sources = sources; }

    @PostMapping
    public ResponseEntity<SourceReferenceResponse> create(@Valid @RequestBody CreateSourceReferenceRequest request,
                                                           Authentication authentication) {
        SourceReferenceResponse response = sources.create(request, authentication);
        return ResponseEntity.created(URI.create("/api/source-references/" + response.id())).body(response);
    }

    @GetMapping("/{id}")
    public SourceReferenceResponse get(@PathVariable @Min(1) long id, Authentication authentication) {
        return sources.get(id, authentication);
    }
}
