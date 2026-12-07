package com.ipguard.repository.product;

import com.ipguard.domain.product.Portfolio;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface PortfolioRepository extends JpaRepository<Portfolio, Long> {
    boolean existsByName(String name);

    @Query("select p from Portfolio p where (:includeArchived = true or p.status = 'ACTIVE') " +
            "and (:search is null or lower(p.name) like lower(concat('%', :search, '%'))) ")
    Page<Portfolio> search(@Param("search") String search, @Param("includeArchived") boolean includeArchived,
                           Pageable pageable);
}
