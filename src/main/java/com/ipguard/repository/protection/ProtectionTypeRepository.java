package com.ipguard.repository.protection;

import com.ipguard.domain.protection.ProtectionType;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface ProtectionTypeRepository extends JpaRepository<ProtectionType, Long> {
    Optional<ProtectionType> findByCodeAndActiveTrue(String code);
    List<ProtectionType> findByActiveTrueOrderByLabelAsc();
}
