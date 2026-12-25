package com.medconnect.auth.repository;

import com.medconnect.auth.entity.RefreshToken;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

public interface RefreshTokenRepository extends JpaRepository<RefreshToken, UUID> {
    Optional<RefreshToken> findByTokenHash(String tokenHash);

    /** Returns 0 if another request already used the token. */
    @Modifying
    @Query("update RefreshToken t set t.revokedAt = :now where t.id = :id and t.revokedAt is null")
    int revoke(UUID id, Instant now);

    /** Used after :since, and the login was not ended meanwhile: then no token of the family would be left. */
    @Query("""
            select count(t) > 0 from RefreshToken t where t.id = :id and t.revokedAt > :since
            and exists (select 1 from RefreshToken next where next.familyId = t.familyId and next.revokedAt is null)""")
    boolean wasJustUsed(UUID id, Instant since);

    @Modifying
    @Query("update RefreshToken t set t.revokedAt = :now where t.familyId = :familyId and t.revokedAt is null")
    void revokeFamily(UUID familyId, Instant now);

    @Modifying
    @Query("update RefreshToken t set t.revokedAt = :now where t.userId = :userId and t.revokedAt is null")
    void revokeAllOfUser(UUID userId, Instant now);

    @Modifying
    @Query("delete from RefreshToken t where t.expiresAt < :before")
    void deleteExpired(Instant before);
}
