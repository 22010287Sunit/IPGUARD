package com.ipguard.commandcenter.api;

import com.ipguard.commandcenter.api.CommandCenterApiModels.QueuePageResponse;
import com.ipguard.commandcenter.api.CommandCenterApiModels.SummaryResponse;
import com.ipguard.commandcenter.service.CommandCenterService;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;

@RestController
@RequestMapping("/api/command-center")
public class CommandCenterController {
    private final CommandCenterService commandCenter;

    public CommandCenterController(CommandCenterService commandCenter) {
        this.commandCenter = commandCenter;
    }

    @GetMapping("/verification-queue")
    public QueuePageResponse verificationQueue(
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size,
            @RequestParam(required = false) String reason,
            @RequestParam(required = false) Long matterId,
            @RequestParam(required = false) String matterNumber,
            @RequestParam(required = false) String recordType,
            Authentication authentication) {
        return commandCenter.verificationQueue(page, size, reason, matterId, matterNumber, recordType, authentication);
    }

    @GetMapping("/deadline-queue")
    public QueuePageResponse deadlineQueue(
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size,
            @RequestParam(required = false) String reason,
            @RequestParam(required = false) Long matterId,
            @RequestParam(required = false) String matterNumber,
            @RequestParam(required = false) LocalDate dueDateFrom,
            @RequestParam(required = false) LocalDate dueDateTo,
            Authentication authentication) {
        return commandCenter.deadlineQueue(page, size, reason, matterId, matterNumber,
                dueDateFrom, dueDateTo, authentication);
    }

    @GetMapping("/unassigned-tasks-queue")
    public QueuePageResponse unassignedTasksQueue(
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size,
            @RequestParam(required = false) String reason,
            @RequestParam(required = false) Long matterId,
            @RequestParam(required = false) String matterNumber,
            Authentication authentication) {
        return commandCenter.unassignedTasksQueue(page, size, reason, matterId, matterNumber, authentication);
    }

    @GetMapping("/summary")
    public SummaryResponse summary(
            @RequestParam(required = false) Long matterId,
            @RequestParam(required = false) String matterNumber,
            @RequestParam(required = false) String verificationReason,
            @RequestParam(required = false) String recordType,
            @RequestParam(required = false) String deadlineReason,
            @RequestParam(required = false) LocalDate dueDateFrom,
            @RequestParam(required = false) LocalDate dueDateTo,
            Authentication authentication) {
        return commandCenter.summary(matterId, matterNumber, verificationReason, recordType,
                deadlineReason, dueDateFrom, dueDateTo, authentication);
    }
}
