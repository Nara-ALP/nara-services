package id.bni.nara.module.gamification.model.entity;

import jakarta.persistence.*;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.OffsetDateTime;

@Entity
@Table(name = "RPG_PROFILES")
@Getter
@Setter
@EqualsAndHashCode(onlyExplicitlyIncluded = true)
@NoArgsConstructor
public class RpgProfile {

    @EqualsAndHashCode.Include
    @Id
    @Column(name = "user_id", nullable = false, length = 36)
    private String userId;

    @Column(name = "rpg_level", nullable = false)
    private Integer rpgLevel = 1;

    @Column(name = "xp", nullable = false)
    private Integer xp = 0;

    @Column(name = "next_level_xp", nullable = false)
    private Integer nextLevelXp = 200;

    @Column(name = "streak_days", nullable = false)
    private Integer streakDays = 0;

    @Column(name = "financial_class_code", nullable = false, length = 32)
    private String financialClassCode = "THE_STRATEGIST";

    @Lob
    @Column(name = "pinned_badge_ids_json", nullable = false)
    private String pinnedBadgeIdsJson = "[]";

    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt;
}
