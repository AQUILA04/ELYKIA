package com.optimize.common.securities.repository;

import com.optimize.common.securities.models.RefreshToken;
import com.optimize.common.securities.models.User;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.Optional;

@Repository
public interface RefreshTokenRepository extends JpaRepository<RefreshToken, Long> {
    Optional<RefreshToken> findByToken(String token);

    @Modifying
    int deleteByUser(User user);

    @Modifying
    @Query("UPDATE refreshtoken r SET r.revoked = true, r.revokedAt = :revokedAt WHERE r.tokenFamily = :family AND r.revoked = false")
    int revokeByTokenFamily(@Param("family") String family, @Param("revokedAt") Instant revokedAt);

    @Modifying
    @Query("UPDATE refreshtoken r SET r.revoked = true, r.revokedAt = :revokedAt WHERE r.user = :user AND r.revoked = false")
    int revokeAllByUser(@Param("user") User user, @Param("revokedAt") Instant revokedAt);
}
