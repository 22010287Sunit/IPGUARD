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
}
