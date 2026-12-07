package com.ipguard.repository.protection;

import com.ipguard.domain.protection.ProtectionProduct;
import com.ipguard.domain.protection.ProtectionProductId;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ProtectionProductRepository extends JpaRepository<ProtectionProduct, ProtectionProductId> {
    Page<ProtectionProduct> findByIdProtectionRecordId(Long protectionRecordId, Pageable pageable);
    Page<ProtectionProduct> findByIdProductId(Long productId, Pageable pageable);
}
