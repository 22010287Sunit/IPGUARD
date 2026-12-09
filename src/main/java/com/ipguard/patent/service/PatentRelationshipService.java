package com.ipguard.patent.service;

import com.ipguard.domain.patent.PatentRelationship;
import com.ipguard.domain.patent.PatentRelationshipState;
import com.ipguard.domain.patent.PatentRelationshipType;
import com.ipguard.patent.api.PatentRelationshipModels.*;
import com.ipguard.product.api.ProductApiModels.PageResponse;
import com.ipguard.product.service.AuditEventWriter;
import com.ipguard.product.service.GlobalPermissionAuthorizer;
import com.ipguard.product.service.GlobalPermissionAuthorizer.ResourceType;
import com.ipguard.product.service.ProductApiExceptions.Conflict;
import com.ipguard.product.service.ProductApiExceptions.NotFound;
import com.ipguard.repository.patent.PatentRecordRepository;
import com.ipguard.repository.patent.PatentRelationshipRepository;
import com.ipguard.repository.patent.SourceReferenceRepository;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
public class PatentRelationshipService {
    private final PatentRelationshipRepository relationships;
    private final PatentRecordRepository patents;
    private final SourceReferenceRepository sources;
    private final GlobalPermissionAuthorizer authorizer;
    private final AuditEventWriter audit;

    public PatentRelationshipService(PatentRelationshipRepository relationships, PatentRecordRepository patents,
            SourceReferenceRepository sources, GlobalPermissionAuthorizer authorizer, AuditEventWriter audit) {
        this.relationships=relationships; this.patents=patents; this.sources=sources;
        this.authorizer=authorizer; this.audit=audit;
    }

    @Transactional
    public Response create(CreateRequest request, Authentication auth) {
        long actor=authorizeBoth(auth,"CREATE_EDIT",request.fromPatentId(),request.toPatentId());
        String type=validatedType(request.relationshipType());
        if(request.fromPatentId().equals(request.toPatentId())) throw new Conflict("A patent cannot be related to itself.","SELF_RELATIONSHIP");
        if(request.sourceReferenceId()!=null && !sources.existsById(request.sourceReferenceId())) throw new NotFound("Source reference",request.sourceReferenceId());
        if(relationships.existsByFromPatentIdAndToPatentIdAndRelationshipType(request.fromPatentId(),request.toPatentId(),type)) throw duplicate();
        PatentRelationship row;
        try {
            row=relationships.saveAndFlush(new PatentRelationship(request.fromPatentId(),request.toPatentId(),type,
                    request.sourceReferenceId(),request.effectiveDate(),actor));
        } catch(DataIntegrityViolationException ex) {
            String message=ex.getMostSpecificCause().getMessage();
            if(message!=null && message.toLowerCase(java.util.Locale.ROOT).contains("uq_patent_relationship_identity")) throw duplicate();
            if(message!=null && message.toLowerCase(java.util.Locale.ROOT).contains("chk_patent_relationship_distinct_patents"))
                throw new Conflict("A patent cannot be related to itself.","SELF_RELATIONSHIP");
            throw ex;
        }
        Response response=response(row); audit.write(actor,"PATENT_RELATIONSHIP",row.getPatentRelationshipId(),"PATENT_RELATIONSHIP_CREATED",null,snapshot(row,actor));
        return response;
    }

    @Transactional(readOnly=true)
    public Response get(long id,Authentication auth) {
        PatentRelationship row=find(id); authorizeBoth(auth,"READ",row.getFromPatentId(),row.getToPatentId()); return response(row);
    }

    @Transactional(readOnly=true)
    public PageResponse<Response> list(long patentId,String direction,int page,int size,Authentication auth) {
        if(!List.of("SOURCE","TARGET","EITHER").contains(direction)) throw new Conflict("direction must be SOURCE, TARGET, or EITHER.","INVALID_RELATIONSHIP_DIRECTION");
        authorizer.requireResource(auth,"READ",ResourceType.PATENT,patentId);
        if(!patents.existsById(patentId)) throw new NotFound("Patent record",patentId);
        var scope=authorizer.readScope(auth);
        Page<PatentRelationship> result=relationships.findScoped(patentId,direction,scope.global(),scope.userId(),
                PageRequest.of(page,size,Sort.unsorted()));
        return new PageResponse<>(result.getContent().stream().map(this::response).toList(),result.getNumber(),result.getSize(),result.getTotalElements(),result.getTotalPages());
    }

    @Transactional
    public Response update(long id,UpdateRequest request,Authentication auth) {
        PatentRelationship row=find(id); long actor=authorizeBoth(auth,"CREATE_EDIT",row.getFromPatentId(),row.getToPatentId());
        if(request.sourceReferenceId()!=null && !sources.existsById(request.sourceReferenceId())) throw new NotFound("Source reference",request.sourceReferenceId());
        Map<String,Object> before=snapshot(row,actor); row.update(request.sourceReferenceId(),request.effectiveDate()); relationships.flush();
        Map<String,Object> after=snapshot(row,actor); audit.write(actor,"PATENT_RELATIONSHIP",id,"PATENT_RELATIONSHIP_UPDATED",before,after); return response(row);
    }

    @Transactional
    public Response review(long id,String decision,Authentication auth) {
        PatentRelationship row=find(id); long actor=authorizeBoth(auth,"VERIFY",row.getFromPatentId(),row.getToPatentId());
        String next=validatedState(decision);
        if(!PatentRelationshipState.CONFIRMED.name().equals(next)&&!PatentRelationshipState.REJECTED.name().equals(next)) throw invalidTransition();
        if(!PatentRelationshipState.PENDING_REVIEW.name().equals(row.getReviewState())) throw invalidTransition();
        Map<String,Object> before=snapshot(row,actor); row.review(next); relationships.flush();
        Map<String,Object> after=snapshot(row,actor); audit.write(actor,"PATENT_RELATIONSHIP",id,"PATENT_RELATIONSHIP_REVIEWED",before,after); return response(row);
    }

    @Transactional
    public Response resubmit(long id,Authentication auth) {
        PatentRelationship row=find(id); long actor=authorizeBoth(auth,"CREATE_EDIT",row.getFromPatentId(),row.getToPatentId());
        if(!PatentRelationshipState.REJECTED.name().equals(row.getReviewState())) throw invalidTransition();
        Map<String,Object> before=snapshot(row,actor); row.resubmit(); relationships.flush();
        Map<String,Object> after=snapshot(row,actor); audit.write(actor,"PATENT_RELATIONSHIP",id,"PATENT_RELATIONSHIP_RESUBMITTED",before,after); return response(row);
    }

    private long authorizeBoth(Authentication auth,String permission,long from,long to) {
        long actor=authorizer.requireResource(auth,permission,ResourceType.PATENT,from);
        authorizer.requireResource(auth,permission,ResourceType.PATENT,to);
        if(!patents.existsById(from)) throw new NotFound("Patent record",from);
        if(!patents.existsById(to)) throw new NotFound("Patent record",to);
        return actor;
    }
    private PatentRelationship find(long id){return relationships.findById(id).orElseThrow(()->new NotFound("Patent relationship",id));}
    private String validatedType(String value){try{return PatentRelationshipType.valueOf(value).name();}catch(RuntimeException ex){throw new Conflict("Unsupported patent relationship type.","INVALID_RELATIONSHIP_TYPE");}}
    private String validatedState(String value){try{return PatentRelationshipState.valueOf(value).name();}catch(RuntimeException ex){throw new Conflict("Unsupported patent relationship review state.","INVALID_RELATIONSHIP_STATE");}}
    private Conflict duplicate(){return new Conflict("This patent relationship already exists for the source, target, and type.","DUPLICATE_PATENT_RELATIONSHIP");}
    private Conflict invalidTransition(){return new Conflict("The patent relationship review transition is not allowed.","INVALID_RELATIONSHIP_TRANSITION");}
    private Response response(PatentRelationship r){return new Response(r.getPatentRelationshipId(),r.getFromPatentId(),r.getToPatentId(),r.getRelationshipType(),r.getReviewState(),r.getSourceReferenceId(),r.getEffectiveDate(),r.getCreatedByUserId(),r.getCreatedAt(),r.getUpdatedAt());}
    private Map<String,Object> snapshot(PatentRelationship r,long actor){Map<String,Object> m=new LinkedHashMap<>();m.put("relationshipId",r.getPatentRelationshipId());m.put("fromPatentId",r.getFromPatentId());m.put("toPatentId",r.getToPatentId());m.put("relationshipType",r.getRelationshipType());m.put("reviewState",r.getReviewState());m.put("sourceReferenceId",r.getSourceReferenceId());m.put("effectiveDate",r.getEffectiveDate());m.put("actorUserId",actor);return m;}
}
