package com.ipguard.domain.protection;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;

import java.io.Serializable;
import java.util.Objects;

@Embeddable
public class ProtectionProductId implements Serializable {
    @Column(name = "protection_record_id", nullable = false)
    private Long protectionRecordId;

    @Column(name = "product_id", nullable = false)
    private Long productId;

    protected ProtectionProductId() { }

    public ProtectionProductId(Long protectionRecordId, Long productId) {
        this.protectionRecordId = protectionRecordId;
        this.productId = productId;
    }

    public Long getProtectionRecordId() { return protectionRecordId; }
    public Long getProductId() { return productId; }

    @Override
    public boolean equals(Object other) {
        return other instanceof ProtectionProductId that
                && Objects.equals(protectionRecordId, that.protectionRecordId)
                && Objects.equals(productId, that.productId);
    }

    @Override
    public int hashCode() { return Objects.hash(protectionRecordId, productId); }
}
