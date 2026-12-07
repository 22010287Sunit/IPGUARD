package com.ipguard.domain.protection;

import jakarta.persistence.Column;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import org.hibernate.annotations.CreationTimestamp;

import java.time.Instant;

@Entity
@Table(name = "protection_product", indexes = {
        @Index(name = "ix_protection_product_product_id", columnList = "product_id"),
        @Index(name = "ix_protection_product_source_reference_id", columnList = "source_reference_id")
})
public class ProtectionProduct {
    @EmbeddedId
    private ProtectionProductId id;

    @Column(name = "association_basis", nullable = false, length = 40)
    private String associationBasis;

    @Column(name = "source_reference_id")
    private Long sourceReferenceId;

    @Column(name = "review_state", nullable = false, length = 20)
    private String reviewState;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false, columnDefinition = "timestamp(6)")
    private Instant createdAt;

    protected ProtectionProduct() { }

    public ProtectionProduct(Long protectionRecordId, Long productId, String associationBasis,
                             Long sourceReferenceId, String reviewState) {
        this.id = new ProtectionProductId(protectionRecordId, productId);
        this.associationBasis = associationBasis;
        this.sourceReferenceId = sourceReferenceId;
        this.reviewState = reviewState;
    }

    public void update(String associationBasis, Long sourceReferenceId, String reviewState) {
        this.associationBasis = associationBasis;
        this.sourceReferenceId = sourceReferenceId;
        this.reviewState = reviewState;
    }

    public ProtectionProductId getId() { return id; }
    public Long getProtectionRecordId() { return id.getProtectionRecordId(); }
    public Long getProductId() { return id.getProductId(); }
    public String getAssociationBasis() { return associationBasis; }
    public Long getSourceReferenceId() { return sourceReferenceId; }
    public String getReviewState() { return reviewState; }
    public Instant getCreatedAt() { return createdAt; }
}
