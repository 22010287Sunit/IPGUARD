package com.ipguard.protection.service;

import com.ipguard.domain.identity.AppUser;
import com.ipguard.domain.protection.ProtectionObservation;
import com.ipguard.protection.api.ProtectionApiMapper;
import com.ipguard.protection.api.ProtectionApiModels.CreateProtectionObservationRequest;
import com.ipguard.protection.api.ProtectionApiModels.CurrentProtectionObservationResponse;
import com.ipguard.protection.api.ProtectionApiModels.ProtectionObservationResponse;
import com.ipguard.product.api.AssociationDisclaimer;
import com.ipguard.product.service.AuditEventWriter;
import com.ipguard.product.service.GlobalPermissionAuthorizer;
import com.ipguard.product.api.ProductApiModels.PageResponse;
import com.ipguard.product.service.ProductApiExceptions.Conflict;
import com.ipguard.product.service.ProductApiExceptions.BadRequest;
import com.ipguard.product.service.ProductApiExceptions.NotFound;
import com.ipguard.repository.identity.AppUserRepository;
import com.ipguard.repository.patent.SourceReferenceRepository;
import com.ipguard.repository.protection.ProtectionObservationRepository;
import com.ipguard.repository.protection.ProtectionRecordRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

@Service
public class ProtectionObservationService {
    private final ProtectionObservationRepository observations;
    private final ProtectionRecordRepository records;
    private final SourceReferenceRepository sources;
    private final AppUserRepository users;
    private final GlobalPermissionAuthorizer authorizer;
    private final AuditEventWriter audit;

    public ProtectionObservationService(ProtectionObservationRepository observations,
            ProtectionRecordRepository records, SourceReferenceRepository sources,
            AppUserRepository users, GlobalPermissionAuthorizer authorizer, AuditEventWriter audit) {
        this.observations = observations;
        this.records = records;
        this.sources = sources;
        this.users = users;
        this.authorizer = authorizer;
        this.audit = audit;
    }

    @Transactional
    public ProtectionObservationResponse create(long recordId, CreateProtectionObservationRequest request,
                                                 Authentication authentication) {
        long actor = authorizer.requireResource(authentication, "CREATE_EDIT",
                GlobalPermissionAuthorizer.ResourceType.PROTECTION_RECORD, recordId);
        if (!records.existsById(recordId)) throw new NotFound("Protection record", recordId);
        if (request.sourceReferenceId() != null && !sources.existsById(request.sourceReferenceId())) {
            throw new NotFound("Source reference", request.sourceReferenceId());
        }
        Long supersedesId = request.supersedesObservationId();
        String correctionReason = clean(request.correctionReason());
        if (supersedesId != null) {
            ProtectionObservation predecessor = observations.findById(supersedesId)
                    .orElseThrow(() -> new NotFound("Protection observation", supersedesId));
            if (!predecessor.getProtectionRecordId().equals(recordId)) {
                throw new Conflict("A correction must supersede an observation for the same protection record.",
                        "INVALID_OBSERVATION_CORRECTION");
            }
            if (observations.existsBySupersedesObservationId(supersedesId)) {
                throw new Conflict("This observation has already been superseded.", "OBSERVATION_ALREADY_SUPERSEDED");
            }
        }
        ProtectionObservation observation = observations.saveAndFlush(new ProtectionObservation(recordId,
                request.reportedStatus().trim(), request.startDate(), request.endDate(),
                clean(request.dateSemantics()), request.sourceReferenceId(), request.observedAt(),
                Instant.now(), actor, supersedesId, correctionReason));
        ProtectionObservationResponse response = views(List.of(observation)).getFirst();
        audit.write(actor, "PROTECTION_OBSERVATION", observation.getProtectionObservationId(),
                "PROTECTION_OBSERVATION_CREATED", null, response);
        return response;
    }

    @Transactional(readOnly = true)
    public PageResponse<ProtectionObservationResponse> history(long recordId, int page, int size,
            Authentication authentication) {
        authorizer.requireResource(authentication, "READ", GlobalPermissionAuthorizer.ResourceType.PROTECTION_RECORD, recordId);
        if (!records.existsById(recordId)) throw new NotFound("Protection record", recordId);
        Page<ProtectionObservation> result = observations.findByProtectionRecordId(recordId,
                PageRequest.of(page, size, Sort.by(Sort.Order.desc("recordedAt"),
                        Sort.Order.desc("protectionObservationId"))));
        return new PageResponse<>(views(result.getContent()), result.getNumber(), result.getSize(),
                result.getTotalElements(), result.getTotalPages());
    }

    @Transactional(readOnly = true)
    public CurrentProtectionObservationResponse current(long recordId, String threshold,
            Authentication authentication) {
        authorizer.requireResource(authentication, "READ",
                GlobalPermissionAuthorizer.ResourceType.PROTECTION_RECORD, recordId);
        if (!records.existsById(recordId)) throw new NotFound("Protection record", recordId);

        String normalizedThreshold = threshold == null ? "VERIFIED" : threshold.trim().toUpperCase(java.util.Locale.ROOT);
        int thresholdRank = verificationRank(normalizedThreshold);
        if (thresholdRank < 0) {
            throw new BadRequest("threshold must be VERIFIED, PENDING_REVIEW, or UNVERIFIED.",
                    "INVALID_VERIFICATION_THRESHOLD");
        }

        List<ProtectionObservation> candidates = observations.findCurrentCandidates(recordId);
        if (candidates.isEmpty()) {
            return new CurrentProtectionObservationResponse(null, List.of(), false, false,
                    AssociationDisclaimer.TEXT);
        }

        List<ProtectionObservation> qualifying = candidates.stream()
                .filter(candidate -> meetsThreshold(candidate.getVerificationState(), thresholdRank))
                .toList();
        if (qualifying.isEmpty()) {
            ProtectionObservation fallback = candidates.getFirst();
            return new CurrentProtectionObservationResponse(views(List.of(fallback)).getFirst(), List.of(),
                    false, false, AssociationDisclaimer.TEXT);
        }

        ProtectionObservation selected = qualifying.getFirst();
        List<ProtectionObservation> competingRows = qualifying.stream().skip(1)
                .filter(candidate -> hasDifferentValue(selected, candidate)).toList();
        List<ProtectionObservationResponse> qualifiedViews = views(qualifying);
        List<ProtectionObservationResponse> competingViews = qualifiedViews.stream().skip(1)
                .filter(candidate -> !Objects.equals(selected.getReportedStatus(), candidate.reportedStatus())
                        || !Objects.equals(selected.getStartDate(), candidate.startDate())
                        || !Objects.equals(selected.getEndDate(), candidate.endDate()))
                .toList();
        return new CurrentProtectionObservationResponse(qualifiedViews.getFirst(), competingViews,
                !competingRows.isEmpty(), true, AssociationDisclaimer.TEXT);
    }

    private boolean hasDifferentValue(ProtectionObservation current, ProtectionObservation other) {
        return !Objects.equals(current.getReportedStatus(), other.getReportedStatus())
                || !Objects.equals(current.getStartDate(), other.getStartDate())
                || !Objects.equals(current.getEndDate(), other.getEndDate());
    }

    private boolean meetsThreshold(String verificationState, int thresholdRank) {
        int rank = verificationRank(verificationState);
        return rank >= thresholdRank && rank >= 0;
    }

    private int verificationRank(String verificationState) {
        return switch (verificationState) {
            case "VERIFIED" -> 3;
            case "PENDING_REVIEW" -> 2;
            case "UNVERIFIED" -> 1;
            default -> -1;
        };
    }

    @Transactional(readOnly = true)
    public ProtectionObservationResponse get(long observationId, Authentication authentication) {
        ProtectionObservation observation = find(observationId);
        authorizer.requireResource(authentication, "READ", GlobalPermissionAuthorizer.ResourceType.PROTECTION_RECORD,
                observation.getProtectionRecordId());
        return views(List.of(observation)).getFirst();
    }

    @Transactional
    public ProtectionObservationResponse submit(long observationId, Authentication authentication) {
        ProtectionObservation observation = find(observationId);
        long actor = authorizer.requireResource(authentication, "CREATE_EDIT",
                GlobalPermissionAuthorizer.ResourceType.PROTECTION_RECORD, observation.getProtectionRecordId());
        if (!"UNVERIFIED".equals(observation.getVerificationState())) {
            throw new Conflict("Only UNVERIFIED observations can be submitted for review.",
                    "INVALID_VERIFICATION_TRANSITION");
        }
        ProtectionObservationResponse before = views(List.of(observation)).getFirst();
        observation.submit();
        observations.flush();
        ProtectionObservationResponse after = views(List.of(observation)).getFirst();
        audit.write(actor, "PROTECTION_OBSERVATION", observationId,
                "PROTECTION_OBSERVATION_SUBMITTED", before, after);
        return after;
    }

    @Transactional
    public ProtectionObservationResponse decide(long observationId, String decision,
            Authentication authentication) {
        ProtectionObservation observation = observations.findByIdForUpdate(observationId)
                .orElseThrow(() -> new NotFound("Protection observation", observationId));
        long actor = authorizer.requireResource(authentication, "VERIFY",
                GlobalPermissionAuthorizer.ResourceType.PROTECTION_RECORD, observation.getProtectionRecordId());
        if (!"VERIFIED".equals(decision) && !"REJECTED".equals(decision)) {
            throw new Conflict("Decision must be VERIFIED or REJECTED.", "INVALID_VERIFICATION_DECISION");
        }
        if (!"PENDING_REVIEW".equals(observation.getVerificationState())) {
            throw new Conflict("Only PENDING_REVIEW observations can be decided.",
                    "INVALID_VERIFICATION_TRANSITION");
        }
        ProtectionObservationResponse before = views(List.of(observation)).getFirst();
        observation.decide(decision, actor, Instant.now());
        observations.flush();
        ProtectionObservationResponse after = views(List.of(observation)).getFirst();
        audit.write(actor, "PROTECTION_OBSERVATION", observationId,
                "PROTECTION_OBSERVATION_DECIDED", before, after);
        return after;
    }

    private ProtectionObservation find(long id) {
        return observations.findById(id).orElseThrow(() -> new NotFound("Protection observation", id));
    }

    private List<ProtectionObservationResponse> views(List<ProtectionObservation> rows) {
        if (rows.isEmpty()) return List.of();
        List<Long> ids = rows.stream().map(ProtectionObservation::getProtectionObservationId).toList();
        List<ProtectionObservation> successors = observations.findBySupersedesObservationIdIn(ids);
        Map<Long, Long> successorIds = successors.stream().collect(Collectors.toMap(
                ProtectionObservation::getSupersedesObservationId,
                ProtectionObservation::getProtectionObservationId));
        Collection<Long> userIds = new ArrayList<>();
        rows.forEach(row -> {
            userIds.add(row.getRecordedByUserId());
            if (row.getVerifiedByUserId() != null) userIds.add(row.getVerifiedByUserId());
        });
        Map<Long, String> names = users.findAllById(userIds).stream()
                .collect(Collectors.toMap(AppUser::getUserId, AppUser::getDisplayName));
        return rows.stream().map(row -> {
            Long successorId = successorIds.get(row.getProtectionObservationId());
            return ProtectionApiMapper.observation(row, names.get(row.getRecordedByUserId()),
                    row.getVerifiedByUserId() == null ? null : names.get(row.getVerifiedByUserId()),
                    successorId != null, successorId);
        }).toList();
    }

    private String clean(String value) { return value == null || value.isBlank() ? null : value.trim(); }
}
