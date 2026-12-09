package com.ipguard.repository.patent;

import com.ipguard.domain.patent.PatentRelationship;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface PatentRelationshipRepository extends JpaRepository<PatentRelationship,Long> {
    boolean existsByFromPatentIdAndToPatentIdAndRelationshipType(Long fromPatentId, Long toPatentId, String relationshipType);
    @Query(value="select r.* from patent_relationship r where (:direction='EITHER' or (:direction='SOURCE' and r.from_patent_id=:patentId) or (:direction='TARGET' and r.to_patent_id=:patentId)) and (:globalAccess=true or (exists(select 1 from portfolio_patent pp join user_role_assignment a on a.portfolio_id=pp.portfolio_id join role_permission rp on rp.role_id=a.role_id join permission pm on pm.permission_id=rp.permission_id where pp.patent_id=r.from_patent_id and a.user_id=:userId and a.scope_type='PORTFOLIO' and (a.expires_at is null or a.expires_at>UTC_TIMESTAMP(6)) and pm.permission_key='READ') and exists(select 1 from portfolio_patent pp join user_role_assignment a on a.portfolio_id=pp.portfolio_id join role_permission rp on rp.role_id=a.role_id join permission pm on pm.permission_id=rp.permission_id where pp.patent_id=r.to_patent_id and a.user_id=:userId and a.scope_type='PORTFOLIO' and (a.expires_at is null or a.expires_at>UTC_TIMESTAMP(6)) and pm.permission_key='READ'))) order by r.patent_relationship_id",
            countQuery="select count(*) from patent_relationship r where (:direction='EITHER' or (:direction='SOURCE' and r.from_patent_id=:patentId) or (:direction='TARGET' and r.to_patent_id=:patentId)) and (:globalAccess=true or (exists(select 1 from portfolio_patent pp join user_role_assignment a on a.portfolio_id=pp.portfolio_id join role_permission rp on rp.role_id=a.role_id join permission pm on pm.permission_id=rp.permission_id where pp.patent_id=r.from_patent_id and a.user_id=:userId and a.scope_type='PORTFOLIO' and (a.expires_at is null or a.expires_at>UTC_TIMESTAMP(6)) and pm.permission_key='READ') and exists(select 1 from portfolio_patent pp join user_role_assignment a on a.portfolio_id=pp.portfolio_id join role_permission rp on rp.role_id=a.role_id join permission pm on pm.permission_id=rp.permission_id where pp.patent_id=r.to_patent_id and a.user_id=:userId and a.scope_type='PORTFOLIO' and (a.expires_at is null or a.expires_at>UTC_TIMESTAMP(6)) and pm.permission_key='READ')))",nativeQuery=true)
    Page<PatentRelationship> findScoped(@Param("patentId") long patentId,@Param("direction") String direction,
            @Param("globalAccess") boolean globalAccess,@Param("userId") long userId,Pageable pageable);
}
