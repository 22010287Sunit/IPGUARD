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

    @Query(value="select p.* from product p where (:includeArchived=true or p.status='ACTIVE') and (:search is null or lower(p.name) like lower(concat('%',:search,'%')) or lower(p.product_code) like lower(concat('%',:search,'%'))) and (:globalAccess=true or exists (select 1 from portfolio_product pp join user_role_assignment a on a.portfolio_id=pp.portfolio_id join role_permission rp on rp.role_id=a.role_id join permission pm on pm.permission_id=rp.permission_id where pp.product_id=p.product_id and a.user_id=:userId and a.scope_type='PORTFOLIO' and (a.expires_at is null or a.expires_at>UTC_TIMESTAMP(6)) and pm.permission_key='READ')) order by p.name,p.product_id",
            countQuery="select count(*) from product p where (:includeArchived=true or p.status='ACTIVE') and (:search is null or lower(p.name) like lower(concat('%',:search,'%')) or lower(p.product_code) like lower(concat('%',:search,'%'))) and (:globalAccess=true or exists (select 1 from portfolio_product pp join user_role_assignment a on a.portfolio_id=pp.portfolio_id join role_permission rp on rp.role_id=a.role_id join permission pm on pm.permission_id=rp.permission_id where pp.product_id=p.product_id and a.user_id=:userId and a.scope_type='PORTFOLIO' and (a.expires_at is null or a.expires_at>UTC_TIMESTAMP(6)) and pm.permission_key='READ'))",nativeQuery=true)
    Page<Product> searchAuthorized(@Param("search") String search,@Param("includeArchived") boolean includeArchived,@Param("globalAccess") boolean globalAccess,@Param("userId") long userId,Pageable pageable);
}
