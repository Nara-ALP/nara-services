package id.bni.nara.module.gamification.model.entity;

import jakarta.persistence.*;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.OffsetDateTime;

@Entity
@Table(name = "USER_BADGES", uniqueConstraints = {
        @UniqueConstraint(columnNames = {"user_id", "badge_code"})
})
@Getter
@Setter
@EqualsAndHashCode(onlyExplicitlyIncluded = true)
@NoArgsConstructor
public class UserBadge {

    @EqualsAndHashCode.Include
    @Id
    @Column(name = "id", nullable = false, length = 36)
    private String id;

    @Column(name = "user_id", nullable = false, length = 36)
    private String userId;

    @Column(name = "badge_code", nullable = false, length = 32)
    private String badgeCode;

    @Column(name = "title", nullable = false, length = 80)
    private String title;

    @Column(name = "description", length = 240)
    private String description;

    @Column(name = "icon_key", nullable = false, length = 40)
    private String iconKey = "sparkles";

    @Column(name = "tier", nullable = false, length = 10)
    private String tier;

    @Column(name = "category", nullable = false, length = 20)
    private String category;

    @Column(name = "progress_current", nullable = false)
    private Integer progressCurrent = 0;

    @Column(name = "progress_target", nullable = false)
    private Integer progressTarget = 1;

    @Column(name = "is_unlocked", nullable = false)
    private Integer isUnlocked = 0;

    @Column(name = "unlocked_at")
    private OffsetDateTime unlockedAt;

    public boolean isUnlockedBadge() {
        return isUnlocked != null && isUnlocked == 1;
    }
}
