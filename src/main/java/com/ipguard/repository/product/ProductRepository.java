package com.ipguard.repository.product;

import com.ipguard.domain.product.Product;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ProductRepository extends JpaRepository<Product, Long> {
    boolean existsByProductCode(String productCode);

    @Query("select (count(p) > 0) from Product p where lower(p.productCode) = lower(:code) and p.productId <> :id")
    boolean existsWithCodeExcludingId(@Param("code") String code, @Param("id") Long id);

    @Query("select p from Product p where (:includeArchived = true or p.status = 'ACTIVE') " +
            "and (:search is null or lower(p.name) like lower(concat('%', :search, '%')) " +
            "or lower(p.productCode) like lower(concat('%', :search, '%'))) ")
    Page<Product> search(@Param("search") String search, @Param("includeArchived") boolean includeArchived,
                         Pageable pageable);
}
