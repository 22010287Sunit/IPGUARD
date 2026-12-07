package com.ipguard.repository.patent;

import com.ipguard.domain.patent.StandardStatusCode;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface StandardStatusCodeRepository extends JpaRepository<StandardStatusCode, Long> {
    Optional<StandardStatusCode> findByStandardStatusCodeIdAndActiveTrue(Long id);
    List<StandardStatusCode> findByStandardStatusCodeIdIn(Collection<Long> ids);
}
