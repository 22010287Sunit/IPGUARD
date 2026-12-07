package com.ipguard.repository.product;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import jakarta.persistence.Table;

import java.io.Serializable;
import java.util.Objects;

@Entity
@Table(name = "portfolio_product")
@IdClass(PortfolioProductLink.Key.class)
public class PortfolioProductLink {
    @Id
    @Column(name = "portfolio_id", nullable = false)
    private Long portfolioId;

    @Id
    @Column(name = "product_id", nullable = false)
    private Long productId;

    @Column(name = "added_by_user_id")
    private Long addedByUserId;

    protected PortfolioProductLink() { }

    public PortfolioProductLink(Long portfolioId, Long productId, Long addedByUserId) {
        this.portfolioId = portfolioId;
        this.productId = productId;
        this.addedByUserId = addedByUserId;
    }

    public Long getPortfolioId() { return portfolioId; }
    public Long getProductId() { return productId; }

    public static class Key implements Serializable {
        private Long portfolioId;
        private Long productId;
        public Key() { }
        public Key(Long portfolioId, Long productId) { this.portfolioId = portfolioId; this.productId = productId; }
        @Override public boolean equals(Object other) {
            return other instanceof Key key && Objects.equals(portfolioId, key.portfolioId)
                    && Objects.equals(productId, key.productId);
        }
        @Override public int hashCode() { return Objects.hash(portfolioId, productId); }
    }
}
