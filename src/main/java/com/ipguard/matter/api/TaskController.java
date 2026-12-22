package com.ipguard.matter.api;

import com.ipguard.matter.api.TaskApiModels.*;
import com.ipguard.matter.service.TaskService;
import com.ipguard.product.api.ProductApiModels.PageResponse;
import com.ipguard.product.api.ProductApiModels.PageResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.net.URI;

@RestController
@RequestMapping("/api/tasks")
public class TaskController {
    private final TaskService tasks;
    public TaskController(TaskService tasks) { this.tasks = tasks; }

    @PostMapping
    public ResponseEntity<TaskResponse> create(@Valid @RequestBody CreateTaskRequest request, Authentication auth) {
        TaskResponse response = tasks.create(request, auth);
        return ResponseEntity.created(URI.create("/api/tasks/" + response.id())).body(response);
    }
    @GetMapping
    public PageResponse<TaskResponse> list(@RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size,
            @RequestParam(required = false) Long matter,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) Long assignee, Authentication auth) {
        return tasks.list(page, size, matter, status, assignee, auth);
    }
    @GetMapping("/{id}")
    public TaskResponse get(@PathVariable @Min(1) long id, Authentication auth) { return tasks.get(id, auth); }
    @GetMapping("/{id}/assignee-options")
    public PageResponse<TaskAssigneeOptionResponse> assigneeOptions(@PathVariable @Min(1) long id,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "50") @Min(1) @Max(100) int size, Authentication auth) {
        return tasks.assigneeOptions(id, page, size, auth);
    }
    @PutMapping("/{id}")
    public TaskResponse update(@PathVariable @Min(1) long id, @Valid @RequestBody UpdateTaskRequest request,
            Authentication auth) { return tasks.update(id, request, auth); }
    @PostMapping("/{id}/transition")
    public TaskResponse transition(@PathVariable @Min(1) long id,
            @Valid @RequestBody TransitionTaskRequest request, Authentication auth) {
        return tasks.transition(id, request.status(), auth);
    }
    @PostMapping("/{id}/assignees/{userId}")
    public TaskResponse addAssignee(@PathVariable @Min(1) long id, @PathVariable @Min(1) long userId,
            Authentication auth) { return tasks.addAssignee(id, userId, auth); }
    @DeleteMapping("/{id}/assignees/{userId}")
    public ResponseEntity<Void> removeAssignee(@PathVariable @Min(1) long id, @PathVariable @Min(1) long userId,
            Authentication auth) {
        tasks.removeAssignee(id, userId, auth);
        return ResponseEntity.noContent().build();
    }
}
