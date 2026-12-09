package com.ipguard.repository.product;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface PortfolioPatentRepository extends JpaRepository<PortfolioPatentLink, PortfolioPatentLink.Key> {
    List<PortfolioPatentLink> findByPortfolioIdIn(List<Long> portfolioIds);
    boolean existsByPortfolioIdAndPatentId(Long portfolioId, Long patentId);
    void deleteByPortfolioIdAndPatentId(Long portfolioId, Long patentId);
}
