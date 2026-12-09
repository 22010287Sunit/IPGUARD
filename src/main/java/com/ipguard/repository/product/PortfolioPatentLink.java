package com.ipguard.repository.product;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import jakarta.persistence.Table;

import java.io.Serializable;
import java.util.Objects;

@Entity
@Table(name = "portfolio_patent")
@IdClass(PortfolioPatentLink.Key.class)
public class PortfolioPatentLink {
    @Id @Column(name = "portfolio_id", nullable = false)
    private Long portfolioId;
    @Id @Column(name = "patent_id", nullable = false)
    private Long patentId;
    @Column(name = "added_by_user_id")
    private Long addedByUserId;

    protected PortfolioPatentLink() { }
    public PortfolioPatentLink(Long portfolioId, Long patentId, Long addedByUserId) {
        this.portfolioId = portfolioId;
        this.patentId = patentId;
        this.addedByUserId = addedByUserId;
    }
    public Long getPortfolioId() { return portfolioId; }
    public Long getPatentId() { return patentId; }

    public static class Key implements Serializable {
        private Long portfolioId;
        private Long patentId;
        public Key() { }
        public Key(Long portfolioId, Long patentId) { this.portfolioId = portfolioId; this.patentId = patentId; }
        @Override public boolean equals(Object other) {
            return other instanceof Key key && Objects.equals(portfolioId, key.portfolioId)
                    && Objects.equals(patentId, key.patentId);
        }
        @Override public int hashCode() { return Objects.hash(portfolioId, patentId); }
    }
}
