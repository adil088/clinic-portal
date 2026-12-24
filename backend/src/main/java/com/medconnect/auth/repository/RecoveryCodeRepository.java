package com.medconnect.auth.repository;

import com.medconnect.auth.entity.RecoveryCode;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import java.util.UUID;

public interface RecoveryCodeRepository extends JpaRepository<RecoveryCode, UUID> {
    long countByUserId(UUID userId);

    /** Returns 1 for only one of two parallel uses. */
    @Modifying
    @Query("delete from RecoveryCode c where c.userId = :userId and c.codeHash = :codeHash")
    int use(UUID userId, String codeHash);

    @Modifying
    @Query("delete from RecoveryCode c where c.userId = :userId")
    void deleteAllOfUser(UUID userId);
}
