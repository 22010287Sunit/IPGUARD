package com.ipguard.repository.patent;

import com.ipguard.domain.patent.PatentStatusObservation;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface PatentStatusObservationRepository extends JpaRepository<PatentStatusObservation, Long> {
    Page<PatentStatusObservation> findByPatentId(Long patentId, Pageable pageable);
    List<PatentStatusObservation> findByPatentId(Long patentId);
    boolean existsBySupersedesObservationId(Long observationId);
    Optional<PatentStatusObservation> findBySupersedesObservationId(Long observationId);
    List<PatentStatusObservation> findBySupersedesObservationIdIn(Collection<Long> observationIds);
}
