package com.ipguard.domain.patent;

import jakarta.persistence.*;
import java.time.Instant;
import java.time.LocalDate;

@Entity
@Table(name="patent_term_observation",uniqueConstraints=@UniqueConstraint(name="uq_patent_term_observation_supersedes",columnNames="supersedes_observation_id"))
public class PatentTermObservation {
    @Id @GeneratedValue(strategy=GenerationType.IDENTITY) @Column(name="patent_term_observation_id") private Long id;
    @Column(name="patent_id",nullable=false) private Long patentId;
    @Column(name="date_kind",nullable=false,length=30) private String dateKind;
    @Column(name="date_value",nullable=false) private LocalDate dateValue;
    @Column(name="calculation_kind",nullable=false,length=30) private String calculationKind;
    @Column(name="rule_version",length=100) private String ruleVersion;
    @Column(name="source_reference_id") private Long sourceReferenceId;
    @Column(name="recorded_by_user_id",nullable=false) private Long recordedByUserId;
    @Column(name="recorded_at",nullable=false,columnDefinition="timestamp(6)") private Instant recordedAt;
    @Column(name="verification_state",nullable=false,length=20) private String verificationState;
    @Column(name="verified_by_user_id") private Long verifiedByUserId;
    @Column(name="verified_at",columnDefinition="timestamp(6)") private Instant verifiedAt;
    @Column(name="supersedes_observation_id") private Long supersedesObservationId;
    @Column(name="correction_reason",length=1000) private String correctionReason;

    protected PatentTermObservation() { }
    public PatentTermObservation(Long patentId,String dateKind,LocalDate dateValue,String calculationKind,String ruleVersion,
            Long sourceReferenceId,Long recorder,Instant recordedAt,Long supersedes,String reason) {
        this.patentId=patentId; this.dateKind=dateKind; this.dateValue=dateValue; this.calculationKind=calculationKind;
        this.ruleVersion=ruleVersion; this.sourceReferenceId=sourceReferenceId; this.recordedByUserId=recorder;
        this.recordedAt=recordedAt; this.supersedesObservationId=supersedes; this.correctionReason=reason;
        this.verificationState="UNVERIFIED";
    }
    public void submit(){if(!"UNVERIFIED".equals(verificationState)) throw new IllegalStateException("Only UNVERIFIED term observations can be submitted."); verificationState="PENDING_REVIEW";}
    public void decide(String decision,Long actor,Instant at){
        if(!"VERIFIED".equals(decision)&&!"REJECTED".equals(decision)) throw new IllegalArgumentException("Decision must be VERIFIED or REJECTED.");
        if(!"PENDING_REVIEW".equals(verificationState)) throw new IllegalStateException("Only PENDING_REVIEW term observations can be decided.");
        verificationState=decision; verifiedByUserId=actor; verifiedAt=at;
    }
    public Long getId(){return id;} public Long getPatentId(){return patentId;} public String getDateKind(){return dateKind;}
    public LocalDate getDateValue(){return dateValue;} public String getCalculationKind(){return calculationKind;}
    public String getRuleVersion(){return ruleVersion;} public Long getSourceReferenceId(){return sourceReferenceId;}
    public Long getRecordedByUserId(){return recordedByUserId;} public Instant getRecordedAt(){return recordedAt;}
    public String getVerificationState(){return verificationState;} public Long getVerifiedByUserId(){return verifiedByUserId;}
    public Instant getVerifiedAt(){return verifiedAt;} public Long getSupersedesObservationId(){return supersedesObservationId;}
    public String getCorrectionReason(){return correctionReason;}
}
