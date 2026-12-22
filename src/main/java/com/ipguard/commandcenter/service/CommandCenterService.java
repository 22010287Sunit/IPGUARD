package com.ipguard.commandcenter.service;

import com.ipguard.commandcenter.api.CommandCenterApiModels.QueuePageResponse;
import com.ipguard.commandcenter.api.CommandCenterApiModels.AppliedFilters;
import com.ipguard.commandcenter.api.CommandCenterApiModels.QueueCounts;
import com.ipguard.commandcenter.api.CommandCenterApiModels.QueueThresholds;
import com.ipguard.commandcenter.api.CommandCenterApiModels.QueueRow;
import com.ipguard.commandcenter.api.CommandCenterApiModels.SummaryResponse;
import com.ipguard.product.api.AssociationDisclaimer;
import com.ipguard.product.service.GlobalPermissionAuthorizer;
import com.ipguard.product.service.ProductApiExceptions.BadRequest;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

@Service
public class CommandCenterService {
    private static final Clock UTC_CLOCK = Clock.systemUTC();
    private static final List<String> VERIFICATION_REASONS =
            List.of("UNVERIFIED", "PENDING_REVIEW", "STALE_VERIFICATION");
    private static final List<String> VERIFICATION_RECORD_TYPES =
            List.of("PATENT_STATUS_OBSERVATION", "PATENT_TERM_OBSERVATION", "PROTECTION_OBSERVATION");
    private static final List<String> DEADLINE_REASONS = List.of("OVERDUE", "APPROACHING");
    private static final List<String> UNASSIGNED_TASK_REASONS = List.of("UNASSIGNED");

    private final CommandCenterRepository repository;
    private final GlobalPermissionAuthorizer authorizer;
    private final int verificationStalenessDays;
    private final int deadlineWarningDays;

    public CommandCenterService(CommandCenterRepository repository, GlobalPermissionAuthorizer authorizer,
            @Value("${ipguard.command-center.verification-staleness-days:90}") int verificationStalenessDays,
            @Value("${ipguard.command-center.deadline-warning-days:14}") int deadlineWarningDays) {
        if (verificationStalenessDays < 0 || deadlineWarningDays < 0) {
            throw new IllegalArgumentException("Command Center thresholds must be zero or greater.");
        }
        this.repository = repository;
        this.authorizer = authorizer;
        this.verificationStalenessDays = verificationStalenessDays;
        this.deadlineWarningDays = deadlineWarningDays;
    }

    @Transactional(readOnly = true)
    public QueuePageResponse verificationQueue(int page, int size, String requestedReason, Long matterId,
            String matterNumber,
            String requestedRecordType, Authentication authentication) {
        validatePage(page, size);
        validateMatterId(matterId);
        String reason = enumFilter(requestedReason, VERIFICATION_REASONS, "INVALID_QUEUE_REASON");
        String recordType = enumFilter(requestedRecordType, VERIFICATION_RECORD_TYPES, "INVALID_RECORD_TYPE");
        DateSnapshot snapshot = dateSnapshot();
        long userId = queryUserId(authentication);
        List<QueueRow> rows = repository.verificationRows(userId, snapshot.utcDate(), verificationStalenessDays,
                reason, matterId, matterNumber, recordType, page, size);
        long total = repository.verificationCount(userId, snapshot.utcDate(), verificationStalenessDays,
                reason, matterId, matterNumber, recordType);
        String disclaimer = rows.stream().anyMatch(row -> "PROTECTION_OBSERVATION".equals(row.linkedRecord().type()))
                ? AssociationDisclaimer.TEXT : null;
        return new QueuePageResponse(rows, page, size, total, totalPages(total, size), snapshot.asOf(),
                snapshot.utcDate(), "UTC_CALENDAR_DATE", verificationStalenessDays, deadlineWarningDays, disclaimer);
    }

    @Transactional(readOnly = true)
    public QueuePageResponse deadlineQueue(int page, int size, String requestedReason, Long matterId,
            String matterNumber,
            LocalDate dueDateFrom, LocalDate dueDateTo, Authentication authentication) {
        validatePage(page, size);
        validateMatterId(matterId);
        validateDateRange(dueDateFrom, dueDateTo);
        String reason = enumFilter(requestedReason, DEADLINE_REASONS, "INVALID_QUEUE_REASON");
        DateSnapshot snapshot = dateSnapshot();
        LocalDate warningEndDate = snapshot.utcDate().plusDays(deadlineWarningDays);
        long userId = queryUserId(authentication);
        List<QueueRow> rows = repository.deadlineRows(userId, snapshot.utcDate(), warningEndDate,
                reason, matterId, matterNumber, dueDateFrom, dueDateTo, page, size);
        long total = repository.deadlineCount(userId, snapshot.utcDate(), warningEndDate,
                reason, matterId, matterNumber, dueDateFrom, dueDateTo);
        return new QueuePageResponse(rows, page, size, total, totalPages(total, size), snapshot.asOf(),
                snapshot.utcDate(), "UTC_CALENDAR_DATE", verificationStalenessDays, deadlineWarningDays, null);
    }

    @Transactional(readOnly = true)
    public QueuePageResponse unassignedTasksQueue(int page, int size, String requestedReason, Long matterId,
            String matterNumber,
            Authentication authentication) {
        validatePage(page, size);
        validateMatterId(matterId);
        String reason = enumFilter(requestedReason, UNASSIGNED_TASK_REASONS, "INVALID_QUEUE_REASON");
        DateSnapshot snapshot = dateSnapshot();
        long userId = queryUserId(authentication);
        List<QueueRow> rows = repository.unassignedTaskRows(userId, reason, matterId, matterNumber, page, size);
        long total = repository.unassignedTaskCount(userId, reason, matterId, matterNumber);
        return new QueuePageResponse(rows, page, size, total, totalPages(total, size), snapshot.asOf(),
                snapshot.utcDate(), "UTC_CALENDAR_DATE", verificationStalenessDays, deadlineWarningDays, null);
    }

    @Transactional(readOnly = true)
    public SummaryResponse summary(Long matterId, String matterNumber, String requestedVerificationReason,
            String requestedRecordType,
            String requestedDeadlineReason, LocalDate dueDateFrom, LocalDate dueDateTo,
            Authentication authentication) {
        validateMatterId(matterId);
        validateDateRange(dueDateFrom, dueDateTo);
        String verificationReason = enumFilter(requestedVerificationReason,
                VERIFICATION_REASONS, "INVALID_QUEUE_REASON");
        String recordType = enumFilter(requestedRecordType, VERIFICATION_RECORD_TYPES, "INVALID_RECORD_TYPE");
        String deadlineReason = enumFilter(requestedDeadlineReason, DEADLINE_REASONS, "INVALID_QUEUE_REASON");
        DateSnapshot snapshot = dateSnapshot();
        LocalDate warningEndDate = snapshot.utcDate().plusDays(deadlineWarningDays);
        long userId = queryUserId(authentication);

        Map<String, Long> verificationByReason = completeCounts(VERIFICATION_REASONS,
                repository.verificationCountsByReason(userId, snapshot.utcDate(), verificationStalenessDays,
                        verificationReason, matterId, matterNumber, recordType));
        Map<String, Long> deadlineByReason = completeCounts(DEADLINE_REASONS,
                repository.deadlineCountsByReason(userId, snapshot.utcDate(), warningEndDate,
                        deadlineReason, matterId, matterNumber, dueDateFrom, dueDateTo));
        Map<String, Long> unassignedByReason = completeCounts(UNASSIGNED_TASK_REASONS,
                repository.unassignedTaskCountsByReason(userId, "UNASSIGNED", matterId, matterNumber));
        String disclaimer = repository.verificationProtectionCount(userId, snapshot.utcDate(),
                verificationStalenessDays, verificationReason, matterId, matterNumber, recordType) > 0
                ? AssociationDisclaimer.TEXT : null;

        return new SummaryResponse(snapshot.asOf(), snapshot.utcDate(), "UTC_CALENDAR_DATE",
                new QueueThresholds(verificationStalenessDays, deadlineWarningDays),
                new AppliedFilters(matterId, matterNumber, verificationReason, recordType, deadlineReason,
                        "UNASSIGNED", dueDateFrom, dueDateTo),
                queueCounts(verificationByReason), queueCounts(deadlineByReason), queueCounts(unassignedByReason),
                disclaimer);
    }

    private DateSnapshot dateSnapshot() {
        Instant asOf = Instant.now(UTC_CLOCK);
        return new DateSnapshot(asOf, asOf.atZone(ZoneOffset.UTC).toLocalDate());
    }

    private long queryUserId(Authentication authentication) {
        Long userId = authorizer.queryUserId(authentication);
        return userId == null ? 0L : userId;
    }

    private String enumFilter(String value, List<String> allowed, String code) {
        if (value == null || value.isBlank()) return null;
        String normalized = value.trim().toUpperCase(Locale.ROOT);
        if (!allowed.contains(normalized)) throw new BadRequest("The requested queue filter is not supported.", code);
        return normalized;
    }

    private void validatePage(int page, int size) {
        if (page < 0 || size < 1 || size > 100) {
            throw new BadRequest("Invalid pagination parameters.", "INVALID_PAGINATION");
        }
    }

    private void validateMatterId(Long matterId) {
        if (matterId != null && matterId < 1) {
            throw new BadRequest("matterId must be positive.", "INVALID_MATTER_ID");
        }
    }

    private void validateDateRange(LocalDate from, LocalDate to) {
        if (from != null && to != null && from.isAfter(to)) {
            throw new BadRequest("dueDateFrom cannot be after dueDateTo.", "INVALID_DUE_DATE_RANGE");
        }
    }

    private int totalPages(long count, int size) {
        return (int) Math.ceil(count / (double) size);
    }

    private Map<String, Long> completeCounts(List<String> reasons, Map<String, Long> queryCounts) {
        Map<String, Long> counts = new LinkedHashMap<>();
        for (String reason : reasons) counts.put(reason, queryCounts.getOrDefault(reason, 0L));
        return counts;
    }

    private QueueCounts queueCounts(Map<String, Long> counts) {
        long total = counts.values().stream().mapToLong(Long::longValue).sum();
        return new QueueCounts(total, counts);
    }

    private record DateSnapshot(Instant asOf, LocalDate utcDate) { }
}
