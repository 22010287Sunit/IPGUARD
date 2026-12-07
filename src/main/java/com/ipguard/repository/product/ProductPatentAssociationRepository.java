package com.ipguard.repository.product;

import com.ipguard.domain.product.ProductPatentAssociation;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ProductPatentAssociationRepository extends JpaRepository<ProductPatentAssociation, Long> {
    boolean existsByProductIdAndPatentIdAndAssociationType(Long productId, Long patentId, String associationType);

    @Query("select a from ProductPatentAssociation a where a.productId=:productId " +
            "and (:includeArchived=true or (exists (select p from Product p where p.productId=a.productId and p.status='ACTIVE') " +
            "and exists (select r from PatentRecord r where r.patentId=a.patentId and r.archived=false)))")
    Page<ProductPatentAssociation> findForProduct(@Param("productId") Long productId,
            @Param("includeArchived") boolean includeArchived, Pageable pageable);

    @Query("select a from ProductPatentAssociation a where a.patentId=:patentId " +
            "and (:includeArchived=true or (exists (select p from Product p where p.productId=a.productId and p.status='ACTIVE') " +
            "and exists (select r from PatentRecord r where r.patentId=a.patentId and r.archived=false)))")
    Page<ProductPatentAssociation> findForPatent(@Param("patentId") Long patentId,
            @Param("includeArchived") boolean includeArchived, Pageable pageable);
}
