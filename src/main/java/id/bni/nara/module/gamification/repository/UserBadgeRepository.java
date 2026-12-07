package id.bni.nara.module.gamification.repository;

import id.bni.nara.module.gamification.model.entity.UserBadge;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface UserBadgeRepository extends JpaRepository<UserBadge, String> {

    @Query("SELECT b FROM UserBadge b WHERE b.userId = :userId ORDER BY b.isUnlocked DESC, b.id ASC")
    List<UserBadge> findAllByUserIdOrdered(@Param("userId") String userId);

    @Query("SELECT b.id FROM UserBadge b WHERE b.userId = :userId AND b.isUnlocked = 1")
    List<String> findUnlockedIdsByUserId(@Param("userId") String userId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT b FROM UserBadge b WHERE b.userId = :userId AND b.badgeCode = :badgeCode")
    Optional<UserBadge> findByUserIdAndBadgeCodeForUpdate(
            @Param("userId") String userId,
            @Param("badgeCode") String badgeCode
    );
}
