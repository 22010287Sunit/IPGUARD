package com.ipguard.patent.api;

import com.ipguard.patent.api.PatentApiModels.CreatePatentRequest;
import com.ipguard.patent.api.PatentApiModels.PatentRecordResponse;
import com.ipguard.patent.api.PatentApiModels.UpdatePatentDescriptionRequest;
import com.ipguard.patent.service.PatentRecordService;
import com.ipguard.product.api.ProductApiModels.PageResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.net.URI;

@RestController
@RequestMapping("/api/patents")
public class PatentRecordController {
    private final PatentRecordService patents;
    public PatentRecordController(PatentRecordService patents) { this.patents = patents; }

    @PostMapping
    public ResponseEntity<PatentRecordResponse> create(@Valid @RequestBody CreatePatentRequest request,
                                                        Authentication authentication) {
        PatentRecordResponse response = patents.create(request, authentication);
        return ResponseEntity.created(URI.create("/api/patents/" + response.id())).body(response);
    }

    @GetMapping
    public PageResponse<PatentRecordResponse> list(@RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size,
            @RequestParam(required = false) @Size(max = 20) String jurisdictionCode,
            @RequestParam(required = false) @Pattern(regexp = "APPLICATION|GRANT") String recordKind,
            @RequestParam(required = false) String search,
            @RequestParam(defaultValue = "false") boolean includeArchived,
            Authentication authentication) {
        return patents.list(page, size, jurisdictionCode, recordKind, search, includeArchived, authentication);
    }

    @GetMapping("/{id}")
    public PatentRecordResponse get(@PathVariable @Min(1) long id, Authentication authentication) {
        return patents.get(id, authentication);
    }

    @PutMapping("/{id}")
    public PatentRecordResponse update(@PathVariable @Min(1) long id,
            @Valid @RequestBody UpdatePatentDescriptionRequest request, Authentication authentication) {
        return patents.updateDescription(id, request, authentication);
    }

    @PostMapping("/{id}/archive")
    public PatentRecordResponse archive(@PathVariable @Min(1) long id, Authentication authentication) {
        return patents.archive(id, authentication);
    }
}
