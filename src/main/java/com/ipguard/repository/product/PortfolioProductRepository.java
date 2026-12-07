package com.ipguard.repository.product;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface PortfolioProductRepository extends JpaRepository<PortfolioProductLink, PortfolioProductLink.Key> {
    List<PortfolioProductLink> findByPortfolioIdIn(List<Long> portfolioIds);
    boolean existsByPortfolioIdAndProductId(Long portfolioId, Long productId);
    void deleteByPortfolioIdAndProductId(Long portfolioId, Long productId);
}
