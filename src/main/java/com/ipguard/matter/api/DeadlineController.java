package com.ipguard.matter.api;

import com.ipguard.matter.api.DeadlineApiModels.*;
import com.ipguard.matter.service.DeadlineService;
import com.ipguard.product.api.ProductApiModels.PageResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.net.URI;
import java.time.LocalDate;

@RestController
@RequestMapping("/api/deadlines")
public class DeadlineController {
    private final DeadlineService deadlines;
    public DeadlineController(DeadlineService deadlines) { this.deadlines = deadlines; }
    @PostMapping
    public ResponseEntity<DeadlineResponse> create(@Valid @RequestBody CreateDeadlineRequest request, Authentication auth) {
        DeadlineResponse response = deadlines.create(request, auth);
        return ResponseEntity.created(URI.create("/api/deadlines/" + response.id())).body(response);
    }
    @GetMapping
    public PageResponse<DeadlineResponse> list(@RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size,
            @RequestParam(required = false) Long matter, @RequestParam(required = false) Long task,
            @RequestParam(required = false) String status, @RequestParam(required = false) String origin,
            @RequestParam(name = "dueFrom", required = false) LocalDate dueFrom,
            @RequestParam(name = "dueTo", required = false) LocalDate dueTo, Authentication auth) {
        return deadlines.list(page, size, matter, task, status, origin, dueFrom, dueTo, auth);
    }
    @GetMapping("/{id}")
    public DeadlineResponse get(@PathVariable @Min(1) long id, Authentication auth) { return deadlines.get(id, auth); }
    @PostMapping("/{id}/supersede")
    public ResponseEntity<DeadlineResponse> supersede(@PathVariable @Min(1) long id,
            @Valid @RequestBody SupersedeDeadlineRequest request, Authentication auth) {
        DeadlineResponse response = deadlines.supersede(id, request, auth);
        return ResponseEntity.created(URI.create("/api/deadlines/" + response.id())).body(response);
    }
    @PostMapping("/{id}/transition")
    public DeadlineResponse transition(@PathVariable @Min(1) long id,
            @Valid @RequestBody TransitionDeadlineRequest request, Authentication auth) {
        return deadlines.transition(id, request.status(), auth);
    }
    @PostMapping("/{id}/verification")
    public DeadlineResponse verify(@PathVariable @Min(1) long id,
            @Valid @RequestBody VerifyDeadlineRequest request, Authentication auth) {
        return deadlines.verify(id, request, auth);
    }
}
