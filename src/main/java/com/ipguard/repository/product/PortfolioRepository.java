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

    @Query(value = "select p.* from portfolio p where (:includeArchived=true or p.status='ACTIVE') " +
            "and (:search is null or lower(p.name) like lower(concat('%',:search,'%'))) " +
            "and (:globalAccess=true or exists (select 1 from user_role_assignment a join role_permission rp on rp.role_id=a.role_id join permission pm on pm.permission_id=rp.permission_id where a.user_id=:userId and a.scope_type='PORTFOLIO' and a.portfolio_id=p.portfolio_id and (a.expires_at is null or a.expires_at>UTC_TIMESTAMP(6)) and pm.permission_key='READ')) order by p.name,p.portfolio_id",
            countQuery = "select count(*) from portfolio p where (:includeArchived=true or p.status='ACTIVE') " +
                    "and (:search is null or lower(p.name) like lower(concat('%',:search,'%'))) " +
                    "and (:globalAccess=true or exists (select 1 from user_role_assignment a join role_permission rp on rp.role_id=a.role_id join permission pm on pm.permission_id=rp.permission_id where a.user_id=:userId and a.scope_type='PORTFOLIO' and a.portfolio_id=p.portfolio_id and (a.expires_at is null or a.expires_at>UTC_TIMESTAMP(6)) and pm.permission_key='READ'))",
            nativeQuery = true)
    Page<Portfolio> searchAuthorized(@Param("search") String search,@Param("includeArchived") boolean includeArchived,
            @Param("globalAccess") boolean globalAccess,@Param("userId") long userId,Pageable pageable);
}
