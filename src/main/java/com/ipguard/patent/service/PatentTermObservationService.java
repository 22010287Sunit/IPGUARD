package com.ipguard.patent.service;

import com.ipguard.domain.patent.*;
import com.ipguard.patent.api.PatentTermObservationModels.*;
import com.ipguard.product.api.ProductApiModels.PageResponse;
import com.ipguard.product.service.AuditEventWriter;
import com.ipguard.product.service.GlobalPermissionAuthorizer;
import com.ipguard.product.service.GlobalPermissionAuthorizer.ResourceType;
import com.ipguard.product.service.ProductApiExceptions.*;
import com.ipguard.repository.identity.AppUserRepository;
import com.ipguard.repository.patent.*;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.*;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.time.Instant;
import java.util.*;
import java.util.stream.Collectors;

@Service
public class PatentTermObservationService {
    private final PatentTermObservationRepository observations;
    private final PatentRecordRepository patents;
    private final SourceReferenceRepository sources;
    private final AppUserRepository users;
    private final GlobalPermissionAuthorizer authorizer;
    private final AuditEventWriter audit;
    private final CurrentObservationSelector selector=new CurrentObservationSelector();

    public PatentTermObservationService(PatentTermObservationRepository observations,PatentRecordRepository patents,
            SourceReferenceRepository sources,AppUserRepository users,GlobalPermissionAuthorizer authorizer,AuditEventWriter audit){
        this.observations=observations;this.patents=patents;this.sources=sources;this.users=users;this.authorizer=authorizer;this.audit=audit;
    }

    @Transactional
    public Response create(long patentId,CreateRequest request,Authentication auth){
        long actor=authorizer.requireResource(auth,"CREATE_EDIT",ResourceType.PATENT,patentId);
        requirePatent(patentId); validateKinds(request.dateKind(),request.calculationKind());
        if(request.sourceReferenceId()!=null&&!sources.existsById(request.sourceReferenceId()))throw new NotFound("Source reference",request.sourceReferenceId());
        Long predecessorId=request.supersedesObservationId(); String reason=clean(request.correctionReason());
        if(predecessorId==null&&reason!=null)throw new BadRequest("correctionReason requires supersedesObservationId.","INVALID_TERM_CORRECTION");
        if(predecessorId!=null){
            if(reason==null)throw new BadRequest("correctionReason is required when superseding an observation.","INVALID_TERM_CORRECTION");
            PatentTermObservation predecessor=observations.findById(predecessorId).orElseThrow(()->new NotFound("Patent term observation",predecessorId));
            authorizer.requireResource(auth,"CREATE_EDIT",ResourceType.PATENT,predecessor.getPatentId());
            if(!predecessor.getPatentId().equals(patentId))throw new Conflict("A correction must reference an observation for the same patent.","CROSS_PATENT_CORRECTION");
            if(!predecessor.getDateKind().equals(request.dateKind()))throw new Conflict("A correction must preserve the original date kind.","TERM_DATE_KIND_MISMATCH");
            if(observations.existsBySupersedesObservationId(predecessorId))throw superseded();
        }
        PatentTermObservation row;
        try{row=observations.saveAndFlush(new PatentTermObservation(patentId,request.dateKind(),request.dateValue(),
                request.calculationKind(),clean(request.ruleVersion()),request.sourceReferenceId(),actor,Instant.now(),predecessorId,reason));}
        catch(DataIntegrityViolationException ex){String msg=ex.getMostSpecificCause().getMessage();if(msg!=null&&msg.toLowerCase(Locale.ROOT).contains("uq_patent_term_observation_supersedes"))throw superseded();throw ex;}
        Response view=views(List.of(row)).getFirst();audit.write(actor,"PATENT_TERM_OBSERVATION",row.getId(),"PATENT_TERM_OBSERVATION_CREATED",null,snapshot(row,actor));return view;
    }

    @Transactional(readOnly=true)
    public PageResponse<Response> history(long patentId,int page,int size,Authentication auth){
        authorizer.requireResource(auth,"READ",ResourceType.PATENT,patentId);requirePatent(patentId);
        Page<PatentTermObservation> result=observations.findByPatentId(patentId,PageRequest.of(page,size,Sort.by(Sort.Order.desc("recordedAt"),Sort.Order.desc("id"))));
        return new PageResponse<>(views(result.getContent()),result.getNumber(),result.getSize(),result.getTotalElements(),result.getTotalPages());
    }

    @Transactional(readOnly=true)
    public CurrentResponse current(long patentId,String minState,Authentication auth){
        authorizer.requireResource(auth,"READ",ResourceType.PATENT,patentId);requirePatent(patentId);
        CurrentObservationSelector.MinState threshold;
        try{threshold=minState==null?CurrentObservationSelector.MinState.VERIFIED:CurrentObservationSelector.MinState.valueOf(minState);}
        catch(IllegalArgumentException e){throw new BadRequest("minState must be exactly VERIFIED or UNVERIFIED.","INVALID_MIN_STATE");}
        List<PatentTermObservation> rows=observations.findByPatentId(patentId);
        Set<Long> superseded=successors(rows).keySet();
        var candidates=rows.stream().map(o->new CurrentObservationSelector.Observation(o.getId(),o.getDateValue().toString(),null,
                o.getDateValue(),o.getRecordedAt(),o.getRecordedAt(),o.getVerificationState(),superseded.contains(o.getId()))).toList();
        var selection=selector.select(candidates,threshold); Map<Long,PatentTermObservation> byId=rows.stream().collect(Collectors.toMap(PatentTermObservation::getId,o->o));
        List<Long> ids=selection.competing().stream().map(CurrentObservationSelector.Observation::id).toList();
        if(selection.selected()!=null)ids=java.util.stream.Stream.concat(java.util.stream.Stream.of(selection.selected().id()),ids.stream()).toList();
        Map<Long,Response> mapped=views(ids.stream().map(byId::get).toList()).stream().collect(Collectors.toMap(Response::id,r->r));
        return new CurrentResponse(selection.selected()==null?null:mapped.get(selection.selected().id()),selection.competing().stream().map(x->mapped.get(x.id())).toList(),selection.conflict(),selection.fallback());
    }

    @Transactional
    public Response submit(long id,Authentication auth){
        PatentTermObservation row=find(id);long actor=authorizer.requireResource(auth,"CREATE_EDIT",ResourceType.PATENT,row.getPatentId());
        if(!"UNVERIFIED".equals(row.getVerificationState()))throw transition();
        Map<String,Object> before=snapshot(row,actor);row.submit();observations.flush();Map<String,Object> after=snapshot(row,actor);
        audit.write(actor,"PATENT_TERM_OBSERVATION",id,"PATENT_TERM_OBSERVATION_SUBMITTED",before,after);return views(List.of(row)).getFirst();
    }

    @Transactional
    public Response decide(long id,String decision,Authentication auth){
        PatentTermObservation row=observations.findByIdForUpdate(id).orElseThrow(()->new NotFound("Patent term observation",id));
        long actor=authorizer.requireResource(auth,"VERIFY",ResourceType.PATENT,row.getPatentId());
        Map<String,Object> before=snapshot(row,actor);
        try{row.decide(decision,actor,Instant.now());}catch(IllegalArgumentException|IllegalStateException e){throw transition();}
        observations.flush();Map<String,Object> after=snapshot(row,actor);audit.write(actor,"PATENT_TERM_OBSERVATION",id,"PATENT_TERM_OBSERVATION_DECIDED",before,after);return views(List.of(row)).getFirst();
    }

    private void validateKinds(String dateKind,String calculationKind){if(!"EXPIRY".equals(dateKind))throw new BadRequest("dateKind must be EXPIRY.","INVALID_TERM_DATE_KIND");if(!Set.of("REPORTED","ENTERED").contains(calculationKind))throw new BadRequest("calculationKind must be REPORTED or ENTERED.","INVALID_TERM_CALCULATION_KIND");}
    private PatentTermObservation find(long id){return observations.findById(id).orElseThrow(()->new NotFound("Patent term observation",id));}
    private void requirePatent(long id){if(!patents.existsById(id))throw new NotFound("Patent record",id);}
    private Map<Long,Long> successors(List<PatentTermObservation> rows){List<Long> ids=rows.stream().map(PatentTermObservation::getId).toList();if(ids.isEmpty())return Map.of();return observations.findBySupersedesObservationIdIn(ids).stream().collect(Collectors.toMap(PatentTermObservation::getSupersedesObservationId,PatentTermObservation::getId));}
    private List<Response> views(List<PatentTermObservation> rows){if(rows.isEmpty())return List.of();Map<Long,Long> next=successors(rows);return rows.stream().map(o->new Response(o.getId(),o.getPatentId(),o.getDateKind(),o.getDateValue(),o.getCalculationKind(),o.getRuleVersion(),o.getSourceReferenceId(),o.getRecordedByUserId(),o.getRecordedAt(),o.getVerificationState(),o.getVerifiedByUserId(),o.getVerifiedAt(),o.getSupersedesObservationId(),o.getCorrectionReason(),next.containsKey(o.getId()),next.get(o.getId()))).toList();}
    private Map<String,Object> snapshot(PatentTermObservation o,long actor){Map<String,Object> m=new LinkedHashMap<>();m.put("observationId",o.getId());m.put("patentId",o.getPatentId());m.put("dateKind",o.getDateKind());m.put("dateValue",o.getDateValue());m.put("calculationKind",o.getCalculationKind());m.put("ruleVersion",o.getRuleVersion());m.put("sourceReferenceId",o.getSourceReferenceId());m.put("verificationState",o.getVerificationState());m.put("supersedesObservationId",o.getSupersedesObservationId());m.put("correctionReason",o.getCorrectionReason());m.put("recordedByUserId",o.getRecordedByUserId());m.put("recordedAt",o.getRecordedAt());m.put("actorUserId",actor);return m;}
    private Conflict superseded(){return new Conflict("This patent term observation has already been superseded.","TERM_OBSERVATION_ALREADY_SUPERSEDED");}
    private Conflict transition(){return new Conflict("The patent term observation verification transition is not allowed.","INVALID_TERM_VERIFICATION_TRANSITION");}
    private String clean(String s){return s==null||s.isBlank()?null:s.trim();}
}
