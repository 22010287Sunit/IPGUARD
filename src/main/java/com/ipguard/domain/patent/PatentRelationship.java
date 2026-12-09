package com.ipguard.domain.patent;

import jakarta.persistence.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;
import java.time.Instant;
import java.time.LocalDate;

@Entity
@Table(name="patent_relationship", uniqueConstraints=@UniqueConstraint(name="uq_patent_relationship_identity", columnNames={"from_patent_id","to_patent_id","relationship_type"}))
public class PatentRelationship {
    @Id @GeneratedValue(strategy=GenerationType.IDENTITY)
    @Column(name="patent_relationship_id", nullable=false) private Long patentRelationshipId;
    @Column(name="from_patent_id",nullable=false) private Long fromPatentId;
    @Column(name="to_patent_id",nullable=false) private Long toPatentId;
    @Column(name="relationship_type",nullable=false,length=40) private String relationshipType;
    @Column(name="review_state",nullable=false,length=20) private String reviewState;
    @Column(name="source_reference_id") private Long sourceReferenceId;
    @Column(name="effective_date") private LocalDate effectiveDate;
    @Column(name="created_by_user_id",nullable=false) private Long createdByUserId;
    @CreationTimestamp @Column(name="created_at",nullable=false,updatable=false,columnDefinition="timestamp(6)") private Instant createdAt;
    @UpdateTimestamp @Column(name="updated_at",nullable=false,columnDefinition="timestamp(6)") private Instant updatedAt;

    protected PatentRelationship() { }
    public PatentRelationship(Long fromPatentId, Long toPatentId, String relationshipType, Long sourceReferenceId,
                              LocalDate effectiveDate, Long createdByUserId) {
        this.fromPatentId=fromPatentId; this.toPatentId=toPatentId; this.relationshipType=relationshipType;
        this.sourceReferenceId=sourceReferenceId; this.effectiveDate=effectiveDate;
        this.createdByUserId=createdByUserId; this.reviewState=PatentRelationshipState.PENDING_REVIEW.name();
    }
    public void update(Long sourceReferenceId, LocalDate effectiveDate) { this.sourceReferenceId=sourceReferenceId; this.effectiveDate=effectiveDate; }
    public void review(String state) {
        if (!PatentRelationshipState.PENDING_REVIEW.name().equals(reviewState)) throw new IllegalStateException("Only PENDING_REVIEW relationships can be reviewed.");
        if (!PatentRelationshipState.CONFIRMED.name().equals(state) && !PatentRelationshipState.REJECTED.name().equals(state)) throw new IllegalArgumentException("Decision must be CONFIRMED or REJECTED.");
        reviewState=state;
    }
    public void resubmit() {
        if (!PatentRelationshipState.REJECTED.name().equals(reviewState)) throw new IllegalStateException("Only REJECTED relationships can be resubmitted.");
        reviewState=PatentRelationshipState.PENDING_REVIEW.name();
    }
    public Long getPatentRelationshipId(){return patentRelationshipId;} public Long getFromPatentId(){return fromPatentId;}
    public Long getToPatentId(){return toPatentId;} public String getRelationshipType(){return relationshipType;}
    public String getReviewState(){return reviewState;} public Long getSourceReferenceId(){return sourceReferenceId;}
    public LocalDate getEffectiveDate(){return effectiveDate;} public Long getCreatedByUserId(){return createdByUserId;}
    public Instant getCreatedAt(){return createdAt;} public Instant getUpdatedAt(){return updatedAt;}
}
