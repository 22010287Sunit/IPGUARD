package com.ipguard.patent.service;

import com.ipguard.domain.identity.AppUser;
import com.ipguard.domain.patent.CurrentObservationSelector;
import com.ipguard.domain.patent.CurrentObservationSelector.MinState;
import com.ipguard.domain.patent.CurrentObservationSelector.Observation;
import com.ipguard.domain.patent.CurrentObservationSelector.Selection;
import com.ipguard.domain.patent.PatentStatusObservation;
import com.ipguard.domain.patent.StandardStatusCode;
import com.ipguard.patent.api.PatentApiModels.CreateStatusObservationRequest;
import com.ipguard.patent.api.PatentApiModels.CurrentStatusResponse;
import com.ipguard.patent.api.PatentApiModels.StatusObservationView;
import com.ipguard.product.service.AuditEventWriter;
import com.ipguard.product.service.GlobalPermissionAuthorizer;
import com.ipguard.product.api.ProductApiModels.PageResponse;
import com.ipguard.repository.identity.AppUserRepository;
import com.ipguard.repository.patent.PatentRecordRepository;
import com.ipguard.repository.patent.PatentStatusObservationRepository;
import com.ipguard.repository.patent.SourceReferenceRepository;
import com.ipguard.repository.patent.StandardStatusCodeRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import static com.ipguard.product.service.ProductApiExceptions.*;

@Service
public class PatentStatusObservationService {
    private final PatentStatusObservationRepository observations;
    private final PatentRecordRepository patents;
    private final StandardStatusCodeRepository statusCodes;
    private final SourceReferenceRepository sources;
    private final AppUserRepository users;
    private final GlobalPermissionAuthorizer authorizer;
    private final AuditEventWriter audit;
    private final CurrentObservationSelector selector = new CurrentObservationSelector();

    public PatentStatusObservationService(PatentStatusObservationRepository observations,
            PatentRecordRepository patents, StandardStatusCodeRepository statusCodes,
            SourceReferenceRepository sources, AppUserRepository users,
            GlobalPermissionAuthorizer authorizer, AuditEventWriter audit) {
        this.observations = observations;
        this.patents = patents;
        this.statusCodes = statusCodes;
        this.sources = sources;
        this.users = users;
        this.authorizer = authorizer;
        this.audit = audit;
    }

    @Transactional
    public StatusObservationView create(long patentId, CreateStatusObservationRequest request,
                                        Authentication authentication) {
        long actor = authorizer.requireResource(authentication, "CREATE_EDIT", GlobalPermissionAuthorizer.ResourceType.PATENT, patentId);
        requirePatent(patentId);
        if (request.observedAt().isAfter(Instant.now())) {
            throw new BadRequest("observedAt cannot be in the future.", "INVALID_OBSERVED_AT");
        }
        Long statusCodeId = request.standardStatusCodeId();
        if (statusCodeId != null && statusCodes.findByStandardStatusCodeIdAndActiveTrue(statusCodeId).isEmpty()) {
            throw new BadRequest("standardStatusCodeId must identify an active status code.", "INVALID_STATUS_CODE");
        }
        if (request.sourceReferenceId() != null && !sources.existsById(request.sourceReferenceId())) {
            throw new NotFound("Source reference", request.sourceReferenceId());
        }

        Long supersedesId = request.supersedesObservationId();
        String correctionReason = clean(request.correctionReason());
        if (supersedesId != null) {
            if (correctionReason == null) {
                throw new BadRequest("correctionReason is required when superseding an observation.", "INVALID_CORRECTION");
            }
            PatentStatusObservation target = observations.findById(supersedesId)
                    .orElseThrow(() -> new NotFound("Status observation", supersedesId));
            if (!target.getPatentId().equals(patentId)) {
                throw new BadRequest("The superseded observation must belong to the same patent.", "INVALID_CORRECTION");
            }
            if (observations.existsBySupersedesObservationId(supersedesId)) {
                throw new Conflict("This observation has already been superseded.", "OBSERVATION_ALREADY_SUPERSEDED");
            }
        }

        PatentStatusObservation observation = observations.saveAndFlush(new PatentStatusObservation(
                patentId, statusCodeId, request.sourceReferenceId(), request.rawStatus().trim(),
                request.statusEffectiveDate(), request.observedAt(), Instant.now(), actor, supersedesId,
                correctionReason, clean(request.notes())));
        StatusObservationView response = views(List.of(observation)).getFirst();
        audit.write(actor, "PATENT_STATUS_OBSERVATION", observation.getStatusObservationId(),
                "PATENT_STATUS_OBSERVATION_CREATED", null, response);
        return response;
    }

    @Transactional(readOnly = true)
    public PageResponse<StatusObservationView> history(long patentId, int page, int size,
                                                       Authentication authentication) {
        authorizer.requireResource(authentication, "READ", GlobalPermissionAuthorizer.ResourceType.PATENT, patentId);
        requirePatent(patentId);
        Page<PatentStatusObservation> result = observations.findByPatentId(patentId,
                PageRequest.of(page, size, Sort.by(Sort.Order.desc("recordedAt"), Sort.Order.desc("statusObservationId"))));
        return new PageResponse<>(views(result.getContent()), result.getNumber(), result.getSize(),
                result.getTotalElements(), result.getTotalPages());
    }

    @Transactional(readOnly = true)
    public CurrentStatusResponse currentStatus(long patentId, String requestedMinState, Authentication authentication) {
        authorizer.requireResource(authentication, "READ", GlobalPermissionAuthorizer.ResourceType.PATENT, patentId);
        requirePatent(patentId);
        MinState minState;
        try {
            minState = requestedMinState == null ? MinState.VERIFIED : MinState.valueOf(requestedMinState);
        } catch (IllegalArgumentException exception) {
            throw new BadRequest("minState must be exactly VERIFIED or UNVERIFIED.", "INVALID_MIN_STATE");
        }

        List<PatentStatusObservation> all = observations.findByPatentId(patentId);
        Map<Long, String> codeMap = statusCodeMap(all);
        Set<Long> supersededIds = successorMap(all).keySet();
        List<Observation> candidates = all.stream().map(row -> new Observation(row.getStatusObservationId(),
                row.getRawStatus(), row.getStandardStatusCodeId() == null ? null : codeMap.get(row.getStandardStatusCodeId()), row.getStatusEffectiveDate(),
                row.getObservedAt(), row.getRecordedAt(), row.getVerificationState(),
                supersededIds.contains(row.getStatusObservationId()))).toList();
        Selection selection = selector.select(candidates, minState);
        Map<Long, PatentStatusObservation> byId = all.stream()
                .collect(Collectors.toMap(PatentStatusObservation::getStatusObservationId, row -> row));
        List<Long> selectedIds = selection.competing().stream().map(Observation::id).toList();
        if (selection.selected() != null) selectedIds = java.util.stream.Stream.concat(
                java.util.stream.Stream.of(selection.selected().id()), selectedIds.stream()).toList();
        List<StatusObservationView> selectedViews = views(selectedIds.stream().map(byId::get).toList());
        Map<Long, StatusObservationView> viewMap = selectedViews.stream()
                .collect(Collectors.toMap(StatusObservationView::id, view -> view));
        StatusObservationView selected = selection.selected() == null ? null : viewMap.get(selection.selected().id());
        List<StatusObservationView> competing = selection.competing().stream()
                .map(item -> viewMap.get(item.id())).toList();
        return new CurrentStatusResponse(selected, competing, selection.conflict(), selection.fallback());
    }

    @Transactional
    public StatusObservationView submit(long observationId, Authentication authentication) {
        PatentStatusObservation observation = find(observationId);
        long actor = authorizer.requireResource(authentication, "CREATE_EDIT",
                GlobalPermissionAuthorizer.ResourceType.PATENT, observation.getPatentId());
        if (!"UNVERIFIED".equals(observation.getVerificationState())) {
            throw new Conflict("Only UNVERIFIED observations can be submitted for review.", "INVALID_VERIFICATION_TRANSITION");
        }
        StatusObservationView before = views(List.of(observation)).getFirst();
        observation.submit();
        observations.flush();
        StatusObservationView after = views(List.of(observation)).getFirst();
        audit.write(actor, "PATENT_STATUS_OBSERVATION", observationId,
                "PATENT_STATUS_OBSERVATION_SUBMITTED", before, after);
        return after;
    }

    @Transactional
    public StatusObservationView decide(long observationId, String decision, Authentication authentication) {
        PatentStatusObservation observation = find(observationId);
        long actor = authorizer.requireResource(authentication, "VERIFY",
                GlobalPermissionAuthorizer.ResourceType.PATENT, observation.getPatentId());
        if (!"PENDING_REVIEW".equals(observation.getVerificationState())) {
            throw new Conflict("Only PENDING_REVIEW observations can be decided.", "INVALID_VERIFICATION_TRANSITION");
        }
        StatusObservationView before = views(List.of(observation)).getFirst();
        observation.decide(decision, actor, Instant.now());
        observations.flush();
        StatusObservationView after = views(List.of(observation)).getFirst();
        audit.write(actor, "PATENT_STATUS_OBSERVATION", observationId,
                "PATENT_STATUS_OBSERVATION_DECIDED", before, after);
        return after;
    }

    private void requirePatent(Long patentId) {
        if (!patents.existsById(patentId)) throw new NotFound("Patent record", patentId);
    }
    private PatentStatusObservation find(long id) {
        return observations.findById(id).orElseThrow(() -> new NotFound("Status observation", id));
    }

    private List<StatusObservationView> views(List<PatentStatusObservation> rows) {
        if (rows.isEmpty()) return List.of();
        List<Long> ids = rows.stream().map(PatentStatusObservation::getStatusObservationId).toList();
        Map<Long, Long> successors = successorMap(rows, ids);
        Map<Long, String> codes = statusCodeMap(rows);
        Set<Long> userIds = new HashSet<>();
        rows.forEach(row -> {
            userIds.add(row.getRecordedByUserId());
            if (row.getVerifiedByUserId() != null) userIds.add(row.getVerifiedByUserId());
        });
        Map<Long, String> names = users.findAllById(userIds).stream()
                .collect(Collectors.toMap(AppUser::getUserId, AppUser::getDisplayName));
        return rows.stream().map(row -> view(row, successors, codes, names)).toList();
    }

    private Map<Long, Long> successorMap(List<PatentStatusObservation> rows) {
        List<Long> ids = rows.stream().map(PatentStatusObservation::getStatusObservationId).toList();
        return successorMap(rows, ids);
    }

    private Map<Long, Long> successorMap(List<PatentStatusObservation> rows, List<Long> ids) {
        if (ids.isEmpty()) return Map.of();
        return observations.findBySupersedesObservationIdIn(ids).stream()
                .collect(Collectors.toMap(PatentStatusObservation::getSupersedesObservationId,
                        PatentStatusObservation::getStatusObservationId));
    }

    private Map<Long, String> statusCodeMap(List<PatentStatusObservation> rows) {
        List<Long> codeIds = rows.stream().map(PatentStatusObservation::getStandardStatusCodeId)
                .filter(java.util.Objects::nonNull).distinct().toList();
        if (codeIds.isEmpty()) return Map.of();
        return statusCodes.findByStandardStatusCodeIdIn(codeIds).stream()
                .collect(Collectors.toMap(StandardStatusCode::getStandardStatusCodeId, StandardStatusCode::getCode));
    }

    private StatusObservationView view(PatentStatusObservation row, Map<Long, Long> successors,
                                       Map<Long, String> codes, Map<Long, String> names) {
        Long successorId = successors.get(row.getStatusObservationId());
        return new StatusObservationView(row.getStatusObservationId(), row.getPatentId(), row.getRawStatus(),
                row.getStandardStatusCodeId(), row.getStandardStatusCodeId() == null ? null : codes.get(row.getStandardStatusCodeId()), row.getSourceReferenceId(),
                row.getStatusEffectiveDate(), row.getObservedAt(), row.getRecordedAt(), row.getRecordedByUserId(),
                names.get(row.getRecordedByUserId()), row.getVerificationState(), row.getVerifiedByUserId(),
                row.getVerifiedByUserId() == null ? null : names.get(row.getVerifiedByUserId()), row.getVerifiedAt(), row.getSupersedesObservationId(),
                row.getCorrectionReason(), row.getNotes(), successorId != null, successorId);
    }

    private String clean(String value) { return value == null || value.isBlank() ? null : value.trim(); }
}
