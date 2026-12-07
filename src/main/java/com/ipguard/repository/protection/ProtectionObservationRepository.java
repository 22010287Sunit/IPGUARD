package com.ipguard.repository.protection;

import com.ipguard.domain.protection.ProtectionObservation;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface ProtectionObservationRepository extends JpaRepository<ProtectionObservation, Long> {
    Page<ProtectionObservation> findByProtectionRecordId(Long protectionRecordId, Pageable pageable);
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select observation from ProtectionObservation observation " +
            "where observation.protectionObservationId = :id")
    Optional<ProtectionObservation> findByIdForUpdate(@Param("id") Long id);
    boolean existsBySupersedesObservationId(Long observationId);
    Optional<ProtectionObservation> findBySupersedesObservationId(Long observationId);
    List<ProtectionObservation> findBySupersedesObservationIdIn(Collection<Long> observationIds);
}
