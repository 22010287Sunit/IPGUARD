package com.ipguard.repository.identity;

import com.ipguard.domain.identity.RolePermission;
import com.ipguard.domain.identity.RolePermissionId;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RolePermissionRepository extends JpaRepository<RolePermission, RolePermissionId> {
}
