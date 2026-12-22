package com.ipguard.repository.identity;

import com.ipguard.domain.identity.AppUser;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import jakarta.persistence.LockModeType;

public interface AppUserRepository extends JpaRepository<AppUser, Long> {

    interface OwnerOption {
        Long getUserId();
        String getDisplayName();
        String getEmail();
    }

    Optional<AppUser> findByEmail(String email);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select u from AppUser u where u.userId = :userId")
    Optional<AppUser> findByIdForUpdate(@Param("userId") long userId);

    boolean existsByEmail(String email);

    Page<AppUser> findAllByOrderByUserIdAsc(Pageable pageable);

    Page<OwnerOption> findByAccountStatusOrderByDisplayNameAscUserIdAsc(String accountStatus, Pageable pageable);
}
