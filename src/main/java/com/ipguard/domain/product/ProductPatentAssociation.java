package com.ipguard.domain.product;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.Instant;

@Entity
@Table(name = "product_patent", uniqueConstraints = @UniqueConstraint(
        name = "uq_product_patent_association", columnNames = {"product_id", "patent_id", "association_type"}),
        indexes = @Index(name = "ix_product_patent_patent_id", columnList = "patent_id"))
public class ProductPatentAssociation {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "product_patent_id", nullable = false)
    private Long productPatentId;
    @Column(name = "product_id", nullable = false)
    private Long productId;
    @Column(name = "patent_id", nullable = false)
    private Long patentId;
    @Column(name = "source_reference_id")
    private Long sourceReferenceId;
    @Column(name = "created_by_user_id", nullable = false)
    private Long createdByUserId;
    @Column(name = "association_type", nullable = false, length = 40)
    private String associationType;
    @Column(name = "rationale", columnDefinition = "text")
    private String rationale;
    @Column(name = "review_state", nullable = false, length = 20)
    private String reviewState;
    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false, columnDefinition = "timestamp(6)")
    private Instant createdAt;
    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false, columnDefinition = "timestamp(6)")
    private Instant updatedAt;

    protected ProductPatentAssociation() { }

    public ProductPatentAssociation(Long productId, Long patentId, Long sourceReferenceId,
                                    Long createdByUserId, String associationType, String rationale) {
        this.productId = productId;
        this.patentId = patentId;
        this.sourceReferenceId = sourceReferenceId;
        this.createdByUserId = createdByUserId;
        this.associationType = associationType;
        this.rationale = rationale;
        this.reviewState = ProductPatentReviewState.PENDING_REVIEW.name();
    }

    public void updateRationale(String rationale) { this.rationale = rationale; }
    public void updateSourceReference(Long sourceReferenceId) { this.sourceReferenceId = sourceReferenceId; }

    public void decide(ProductPatentReviewState decision) {
        ProductPatentReviewState current;
        try {
            current = ProductPatentReviewState.valueOf(reviewState);
        } catch (IllegalArgumentException | NullPointerException exception) {
            throw new IllegalStateException("Stored association review state is invalid.", exception);
        }
        if (current != ProductPatentReviewState.PENDING_REVIEW
                || (decision != ProductPatentReviewState.CONFIRMED && decision != ProductPatentReviewState.REJECTED)) {
            throw new IllegalStateException("Invalid association review transition.");
        }
        reviewState = decision.name();
    }

    public Long getProductPatentId() { return productPatentId; }
    public Long getProductId() { return productId; }
    public Long getPatentId() { return patentId; }
    public Long getSourceReferenceId() { return sourceReferenceId; }
    public Long getCreatedByUserId() { return createdByUserId; }
    public String getAssociationType() { return associationType; }
    public String getRationale() { return rationale; }
    public String getReviewState() { return reviewState; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
}
