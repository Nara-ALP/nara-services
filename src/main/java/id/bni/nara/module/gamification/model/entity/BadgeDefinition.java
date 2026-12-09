package id.bni.nara.module.gamification.model.entity;

import jakarta.persistence.*;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.OffsetDateTime;

/** Master badge catalog (V6). USER_BADGES rows are per-customer copies of these definitions. */
@Entity
@Table(name = "BADGE_DEFINITIONS")
@Getter
@Setter
@EqualsAndHashCode(onlyExplicitlyIncluded = true)
@NoArgsConstructor
public class BadgeDefinition {

    @EqualsAndHashCode.Include
    @Id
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

    @Column(name = "default_target", nullable = false)
    private Integer defaultTarget = 1;

    @Column(name = "xp_bonus", nullable = false)
    private Integer xpBonus = 25;

    @Column(name = "is_active", nullable = false)
    private Integer isActive = 1;

    @Column(name = "created_at", nullable = false)
    private OffsetDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt;

    public boolean isActiveBadge() {
        return isActive != null && isActive == 1;
    }
}
