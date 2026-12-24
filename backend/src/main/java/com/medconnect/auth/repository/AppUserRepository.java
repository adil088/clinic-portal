package com.medconnect.auth.repository;

import com.medconnect.auth.entity.AppUser;
import com.medconnect.auth.entity.Role;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

public interface AppUserRepository extends JpaRepository<AppUser, UUID> {
    /** Not through the entity: its version check would reject two logins at the same moment. */
    @Modifying
    @Query("update AppUser u set u.lastLoginAt = :now where u.id = :id")
    void touchLastLogin(UUID id, Instant now);

    /** Returns 0 if this code or a later one was used already. */
    @Modifying
    @Query("update AppUser u set u.totpLastStep = :step where u.id = :id and u.totpLastStep < :step")
    int useTotpStep(UUID id, long step);

    Optional<AppUser> findByEmail(String email);

    boolean existsByEmail(String email);

    boolean existsByRole(Role role);

    Optional<AppUser> findByIdAndClinicId(UUID id, UUID clinicId);

    Page<AppUser> findByClinicId(UUID clinicId, Pageable pageable);
}
