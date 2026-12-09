package id.bni.nara.module.gamification.repository;

import id.bni.nara.module.gamification.model.entity.UserBadge;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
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

    /** Unlocked count per badge code (Web Admin badge list). */
    @Query("SELECT b.badgeCode AS badgeCode, COUNT(b) AS unlockedCount FROM UserBadge b WHERE b.isUnlocked = 1 GROUP BY b.badgeCode")
    List<BadgeUnlockCount> countUnlockedByBadgeCode();

    long countByBadgeCodeAndIsUnlocked(String badgeCode, Integer isUnlocked);

    /** Keeps the denormalized customer copies in sync when an admin edits a badge definition; progress is untouched. */
    @Modifying
    @Query("""
            UPDATE UserBadge b
            SET b.title = :title, b.description = :description, b.iconKey = :iconKey, b.tier = :tier, b.category = :category
            WHERE b.badgeCode = :badgeCode
            """)
    int syncDisplayFields(
            @Param("badgeCode") String badgeCode,
            @Param("title") String title,
            @Param("description") String description,
            @Param("iconKey") String iconKey,
            @Param("tier") String tier,
            @Param("category") String category
    );

    /**
     * Ensures every recipient of a published quest template owns a locked copy of its reward badge, so the
     * existing claim flow (GamificationService) can unlock it. Bulk MERGE — one statement for all recipients.
     */
    @Modifying
    @Query(value = """
            MERGE INTO USER_BADGES ub
            USING (
                SELECT q.user_id, d.badge_code, d.title, d.description, d.icon_key, d.tier, d.category, d.default_target
                FROM USER_QUESTS q
                JOIN BADGE_DEFINITIONS d ON d.badge_code = q.reward_badge_code
                WHERE q.template_id = :templateId
            ) s
            ON (ub.user_id = s.user_id AND ub.badge_code = s.badge_code)
            WHEN NOT MATCHED THEN
                INSERT (id, user_id, badge_code, title, description, icon_key, tier, category,
                        progress_current, progress_target, is_unlocked)
                VALUES ('ub_' || LOWER(RAWTOHEX(SYS_GUID())), s.user_id, s.badge_code, s.title, s.description,
                        s.icon_key, s.tier, s.category, 0, s.default_target, 0)
            """, nativeQuery = true)
    int ensureLockedBadgeForTemplateRecipients(@Param("templateId") String templateId);

    interface BadgeUnlockCount {
        String getBadgeCode();

        Number getUnlockedCount();
    }
}
