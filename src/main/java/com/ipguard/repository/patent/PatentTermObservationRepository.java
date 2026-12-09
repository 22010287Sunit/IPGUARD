package com.ipguard.repository.patent;

import com.ipguard.domain.patent.PatentTermObservation;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface PatentTermObservationRepository extends JpaRepository<PatentTermObservation,Long> {
    Page<PatentTermObservation> findByPatentId(Long patentId,Pageable pageable);
    List<PatentTermObservation> findByPatentId(Long patentId);
    boolean existsBySupersedesObservationId(Long id);
    List<PatentTermObservation> findBySupersedesObservationIdIn(Collection<Long> ids);
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select o from PatentTermObservation o where o.id=:id")
    Optional<PatentTermObservation> findByIdForUpdate(@Param("id") Long id);
}
