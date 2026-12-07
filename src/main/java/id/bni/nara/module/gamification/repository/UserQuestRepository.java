package id.bni.nara.module.gamification.repository;

import id.bni.nara.module.gamification.model.entity.UserQuest;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

public interface UserQuestRepository extends JpaRepository<UserQuest, String> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT q FROM UserQuest q WHERE q.id = :id AND q.userId = :userId")
    Optional<UserQuest> findByIdAndUserIdForUpdate(@Param("id") String id, @Param("userId") String userId);

    List<UserQuest> findByUserIdOrderByCreatedAtAsc(String userId);

    /**
     * Bulk progress update for active SPEND_CAP quests. Intentionally no clearAutomatically:
     * callers (transfers / assistant top-up) hold other managed entities in the same transaction.
     */
    @Modifying
    @Query("""
            UPDATE UserQuest q
            SET q.currentSpend = q.currentSpend + :amount
            WHERE q.userId = :userId
              AND q.status = 'ACTIVE'
              AND q.questType = 'SPEND_CAP'
              AND (q.categoryCode = :categoryCode OR q.categoryCode = 'ALL')
            """)
    int addSpendToActiveSpendCapQuests(
            @Param("userId") String userId,
            @Param("categoryCode") String categoryCode,
            @Param("amount") BigDecimal amount
    );

    @Modifying
    @Query("""
            UPDATE UserQuest q
            SET q.currentCount = q.currentCount + 1,
                q.status = CASE
                    WHEN q.targetCount IS NOT NULL AND (q.currentCount + 1) >= q.targetCount THEN 'COMPLETED'
                    ELSE q.status
                END
            WHERE q.userId = :userId
              AND q.status = 'ACTIVE'
              AND q.questType = 'ACTION_COUNT'
              AND (q.categoryCode = :categoryCode OR q.categoryCode = 'ALL')
            """)
    int incrementActiveActionCountQuests(
            @Param("userId") String userId,
            @Param("categoryCode") String categoryCode
    );
}
