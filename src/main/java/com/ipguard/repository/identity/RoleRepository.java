package com.ipguard.repository.identity;

import com.ipguard.domain.identity.Role;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface RoleRepository extends JpaRepository<Role, Long> {

    Optional<Role> findByRoleKey(String roleKey);
}
