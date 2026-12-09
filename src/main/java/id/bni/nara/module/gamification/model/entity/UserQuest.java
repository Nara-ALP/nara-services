package id.bni.nara.module.gamification.model.entity;

import jakarta.persistence.*;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

@Entity
@Table(name = "USER_QUESTS")
@Getter
@Setter
@EqualsAndHashCode(onlyExplicitlyIncluded = true)
@NoArgsConstructor
public class UserQuest {

    @EqualsAndHashCode.Include
    @Id
    @Column(name = "id", nullable = false, length = 36)
    private String id;

    @Column(name = "user_id", nullable = false, length = 36)
    private String userId;

    /** Source QUEST_TEMPLATES.id when published by an admin; null for legacy / seeded quests. */
    @Column(name = "template_id", length = 36)
    private String templateId;

    @Column(name = "quest_type", nullable = false, length = 16)
    private String questType;

    @Column(name = "category_code", nullable = false, length = 32)
    private String categoryCode;

    @Column(name = "title", nullable = false, length = 160)
    private String title;

    @Column(name = "description", length = 300)
    private String description;

    @Column(name = "target_limit", precision = 18, scale = 2)
    private BigDecimal targetLimit;

    @Column(name = "current_spend", nullable = false, precision = 18, scale = 2)
    private BigDecimal currentSpend = BigDecimal.ZERO;

    @Column(name = "target_count")
    private Integer targetCount;

    @Column(name = "current_count", nullable = false)
    private Integer currentCount = 0;

    @Column(name = "status", nullable = false, length = 12)
    private String status;

    @Column(name = "reward_badge_code", length = 32)
    private String rewardBadgeCode;

    @Column(name = "reward_voucher_title", nullable = false, length = 120)
    private String rewardVoucherTitle;

    @Column(name = "reward_discount_amount", nullable = false, precision = 18, scale = 2)
    private BigDecimal rewardDiscountAmount;

    @Column(name = "expires_at", nullable = false)
    private OffsetDateTime expiresAt;

    @Column(name = "claimed_at")
    private OffsetDateTime claimedAt;

    @Column(name = "created_at", nullable = false)
    private OffsetDateTime createdAt;
}
