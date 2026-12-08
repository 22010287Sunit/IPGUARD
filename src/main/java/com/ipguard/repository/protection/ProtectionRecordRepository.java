package com.ipguard.repository.protection;

import com.ipguard.domain.protection.ProtectionRecord;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ProtectionRecordRepository extends JpaRepository<ProtectionRecord, Long> {
    @Query("select p from ProtectionRecord p " +
            "where (:includeArchived = true or p.archived = false) " +
            "and (:jurisdictionCode is null or exists (select j from Jurisdiction j " +
            "where j.jurisdictionId = p.jurisdictionId and j.code = :jurisdictionCode)) " +
            "and (:protectionTypeCode is null or exists (select t from ProtectionType t " +
            "where t.protectionTypeId = p.protectionTypeId and t.code = :protectionTypeCode)) " +
            "and (:productId is null or exists (select pp from ProtectionProduct pp " +
            "where pp.id.protectionRecordId = p.protectionRecordId and pp.id.productId = :productId)) " +
            "and ((:status is null and :dateFrom is null and :dateTo is null) or exists (" +
            "select o from ProtectionObservation o where o.protectionRecordId = p.protectionRecordId " +
            "and (:status is null or lower(o.reportedStatus) = lower(:status)) " +
            "and ((:dateFrom is null and :dateTo is null) or " +
            "((o.startDate is not null or o.endDate is not null) " +
            "and (:dateFrom is null or o.endDate is null or o.endDate >= :dateFrom) " +
            "and (:dateTo is null or o.startDate is null or o.startDate <= :dateTo)))))")
    Page<ProtectionRecord> search(@Param("jurisdictionCode") String jurisdictionCode,
                                 @Param("protectionTypeCode") String protectionTypeCode,
                                 @Param("productId") Long productId,
                                 @Param("status") String status,
                                 @Param("dateFrom") java.time.LocalDate dateFrom,
                                 @Param("dateTo") java.time.LocalDate dateTo,
                                 @Param("includeArchived") boolean includeArchived,
                                 Pageable pageable);

    @Query(value="select r.* from protection_record r where (:includeArchived=true or r.archived=false) " +
            "and (:jurisdictionCode is null or exists(select 1 from jurisdiction j where j.jurisdiction_id=r.jurisdiction_id and j.code=:jurisdictionCode)) " +
            "and (:protectionTypeCode is null or exists(select 1 from protection_type t where t.protection_type_id=r.protection_type_id and t.code=:protectionTypeCode)) " +
            "and (:productId is null or exists(select 1 from protection_product x where x.protection_record_id=r.protection_record_id and x.product_id=:productId)) " +
            "and ((:status is null and :dateFrom is null and :dateTo is null) or exists(select 1 from protection_observation o where o.protection_record_id=r.protection_record_id and (:status is null or lower(o.reported_status)=lower(:status)) and ((:dateFrom is null and :dateTo is null) or ((o.start_date is not null or o.end_date is not null) and (:dateFrom is null or o.end_date is null or o.end_date>=:dateFrom) and (:dateTo is null or o.start_date is null or o.start_date<=:dateTo))))) " +
            "and (:globalAccess=true or exists(select 1 from protection_product x join portfolio_product pp on pp.product_id=x.product_id join user_role_assignment a on a.portfolio_id=pp.portfolio_id join role_permission rp on rp.role_id=a.role_id join permission pm on pm.permission_id=rp.permission_id where x.protection_record_id=r.protection_record_id and a.user_id=:userId and a.scope_type='PORTFOLIO' and (a.expires_at is null or a.expires_at>UTC_TIMESTAMP(6)) and pm.permission_key='READ')) order by r.protection_record_id",
            countQuery="select count(*) from protection_record r where (:includeArchived=true or r.archived=false) " +
            "and (:jurisdictionCode is null or exists(select 1 from jurisdiction j where j.jurisdiction_id=r.jurisdiction_id and j.code=:jurisdictionCode)) " +
            "and (:protectionTypeCode is null or exists(select 1 from protection_type t where t.protection_type_id=r.protection_type_id and t.code=:protectionTypeCode)) " +
            "and (:productId is null or exists(select 1 from protection_product x where x.protection_record_id=r.protection_record_id and x.product_id=:productId)) " +
            "and ((:status is null and :dateFrom is null and :dateTo is null) or exists(select 1 from protection_observation o where o.protection_record_id=r.protection_record_id and (:status is null or lower(o.reported_status)=lower(:status)) and ((:dateFrom is null and :dateTo is null) or ((o.start_date is not null or o.end_date is not null) and (:dateFrom is null or o.end_date is null or o.end_date>=:dateFrom) and (:dateTo is null or o.start_date is null or o.start_date<=:dateTo))))) " +
            "and (:globalAccess=true or exists(select 1 from protection_product x join portfolio_product pp on pp.product_id=x.product_id join user_role_assignment a on a.portfolio_id=pp.portfolio_id join role_permission rp on rp.role_id=a.role_id join permission pm on pm.permission_id=rp.permission_id where x.protection_record_id=r.protection_record_id and a.user_id=:userId and a.scope_type='PORTFOLIO' and (a.expires_at is null or a.expires_at>UTC_TIMESTAMP(6)) and pm.permission_key='READ'))",
            nativeQuery=true)
    Page<ProtectionRecord> searchAuthorized(@Param("jurisdictionCode") String jurisdictionCode,
            @Param("protectionTypeCode") String protectionTypeCode,@Param("productId") Long productId,
            @Param("status") String status,@Param("dateFrom") java.time.LocalDate dateFrom,
            @Param("dateTo") java.time.LocalDate dateTo,@Param("includeArchived") boolean includeArchived,
            @Param("globalAccess") boolean globalAccess,@Param("userId") long userId,Pageable pageable);
}
