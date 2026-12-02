package id.bni.nara.modules.auth;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.OffsetDateTime;
import java.util.Optional;

public interface AuthSessionRepository extends JpaRepository<AuthSessionEntity, String> {
    Optional<AuthSessionEntity> findByRefreshTokenHash(String refreshTokenHash);

    @Modifying
    @Query("UPDATE AuthSessionEntity s SET s.revokedAt = :revokedAt WHERE s.userId = :userId AND s.revokedAt IS NULL")
    int revokeAllActiveByUserId(@Param("userId") String userId, @Param("revokedAt") OffsetDateTime revokedAt);
}
