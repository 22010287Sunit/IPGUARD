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
}
