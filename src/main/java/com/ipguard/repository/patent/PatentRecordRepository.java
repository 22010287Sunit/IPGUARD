package com.ipguard.repository.patent;

import com.ipguard.domain.patent.PatentRecord;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface PatentRecordRepository extends JpaRepository<PatentRecord, Long> {
    boolean existsByJurisdictionIdAndNormalizedIdentifierAndRecordKind(
            Long jurisdictionId, String normalizedIdentifier, String recordKind);

    @Query("select p from PatentRecord p " +
            "where (:includeArchived=true or p.archived=false) " +
            "and (:jurisdictionCode is null or p.jurisdictionId=(select j.jurisdictionId from Jurisdiction j where j.code=:jurisdictionCode)) " +
            "and (:recordKind is null or p.recordKind=:recordKind) " +
            "and (:search is null or lower(p.identifierDisplay) like lower(concat('%',:search,'%')) " +
            "or lower(p.title) like lower(concat('%',:search,'%'))) ")
    Page<PatentRecord> search(@Param("jurisdictionCode") String jurisdictionCode,
                              @Param("recordKind") String recordKind,
                              @Param("search") String search,
                              @Param("includeArchived") boolean includeArchived,
                              Pageable pageable);

    @Query(value="select p.* from patent_record p join jurisdiction j on j.jurisdiction_id=p.jurisdiction_id where (:includeArchived=true or p.archived=false) and (:jurisdictionCode is null or j.code=:jurisdictionCode) and (:recordKind is null or p.record_kind=:recordKind) and (:search is null or lower(p.identifier_display) like lower(concat('%',:search,'%')) or lower(p.title) like lower(concat('%',:search,'%'))) and (:globalAccess=true or exists (select 1 from portfolio_patent pp join user_role_assignment a on a.portfolio_id=pp.portfolio_id join role_permission rp on rp.role_id=a.role_id join permission pm on pm.permission_id=rp.permission_id where pp.patent_id=p.patent_id and a.user_id=:userId and a.scope_type='PORTFOLIO' and (a.expires_at is null or a.expires_at>UTC_TIMESTAMP(6)) and pm.permission_key='READ')) order by p.identifier_display,p.patent_id",
            countQuery="select count(*) from patent_record p join jurisdiction j on j.jurisdiction_id=p.jurisdiction_id where (:includeArchived=true or p.archived=false) and (:jurisdictionCode is null or j.code=:jurisdictionCode) and (:recordKind is null or p.record_kind=:recordKind) and (:search is null or lower(p.identifier_display) like lower(concat('%',:search,'%')) or lower(p.title) like lower(concat('%',:search,'%'))) and (:globalAccess=true or exists (select 1 from portfolio_patent pp join user_role_assignment a on a.portfolio_id=pp.portfolio_id join role_permission rp on rp.role_id=a.role_id join permission pm on pm.permission_id=rp.permission_id where pp.patent_id=p.patent_id and a.user_id=:userId and a.scope_type='PORTFOLIO' and (a.expires_at is null or a.expires_at>UTC_TIMESTAMP(6)) and pm.permission_key='READ'))",nativeQuery=true)
    Page<PatentRecord> searchAuthorized(@Param("jurisdictionCode") String jurisdictionCode,@Param("recordKind") String recordKind,@Param("search") String search,@Param("includeArchived") boolean includeArchived,@Param("globalAccess") boolean globalAccess,@Param("userId") long userId,Pageable pageable);
}
