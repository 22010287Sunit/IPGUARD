package com.ipguard.commandcenter.api;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

public final class CommandCenterApiModels {
    private CommandCenterApiModels() { }

    public record QueueOwner(long userId, String displayName) { }

    public record LinkedRecord(String type, long id, String label) { }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record QueueRow(String reason, String severity, LinkedRecord linkedRecord,
            QueueOwner owner, LocalDate dueDate, Long ageDays, String nextAction, String sourcePath) { }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record QueuePageResponse(List<QueueRow> content, int pageNumber, int pageSize,
            long totalElements, int totalPages, Instant asOf, LocalDate utcDate, String dateBasis,
            int verificationStalenessDays, int deadlineWarningDays, String protectionDisclaimer) { }

    public record QueueCounts(long total, Map<String, Long> byReason) { }

    public record QueueThresholds(int verificationStalenessDays, int deadlineWarningDays) { }

    public record AppliedFilters(Long matterId, String matterNumber, String verificationReason, String recordType,
            String deadlineReason, String unassignedTaskReason, LocalDate dueDateFrom, LocalDate dueDateTo) { }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record SummaryResponse(Instant asOf, LocalDate utcDate, String dateBasis,
            QueueThresholds thresholds, AppliedFilters appliedFilters,
            QueueCounts verification, QueueCounts deadlines, QueueCounts unassignedTasks,
            String protectionDisclaimer) { }
}
