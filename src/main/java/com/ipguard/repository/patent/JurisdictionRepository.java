package com.ipguard.repository.patent;

import com.ipguard.domain.patent.Jurisdiction;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface JurisdictionRepository extends JpaRepository<Jurisdiction, Long> {
    Optional<Jurisdiction> findByCodeAndActiveTrue(String code);
    List<Jurisdiction> findAllByActiveTrueOrderByCodeAsc();
}
