package id.bni.nara.module.gamification.model.entity;

import jakarta.persistence.*;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

/** Admin-authored quest template (V6). Publishing copies it into USER_QUESTS rows (template_id). */
@Entity
@Table(name = "QUEST_TEMPLATES")
@Getter
@Setter
@EqualsAndHashCode(onlyExplicitlyIncluded = true)
@NoArgsConstructor
public class QuestTemplate {

    @EqualsAndHashCode.Include
    @Id
    @Column(name = "id", nullable = false, length = 36)
    private String id;

    @Column(name = "code", nullable = false, unique = true, length = 48)
    private String code;

    @Column(name = "title", nullable = false, length = 160)
    private String title;

    @Column(name = "description", length = 300)
    private String description;

    @Column(name = "quest_type", nullable = false, length = 16)
    private String questType;

    @Column(name = "category_code", nullable = false, length = 32)
    private String categoryCode;

    @Column(name = "target_limit", precision = 18, scale = 2)
    private BigDecimal targetLimit;

    @Column(name = "target_count")
    private Integer targetCount;

    @Column(name = "reward_badge_code", length = 32)
    private String rewardBadgeCode;

    @Column(name = "reward_voucher_title", nullable = false, length = 120)
    private String rewardVoucherTitle;

    @Column(name = "reward_merchant_scope", length = 120)
    private String rewardMerchantScope;

    @Column(name = "reward_discount_amount", nullable = false, precision = 18, scale = 2)
    private BigDecimal rewardDiscountAmount;

    @Column(name = "duration_days", nullable = false)
    private Integer durationDays = 7;

    @Column(name = "is_active", nullable = false)
    private Integer isActive = 1;

    @Column(name = "published_at")
    private OffsetDateTime publishedAt;

    @Column(name = "created_by", length = 36)
    private String createdBy;

    @Column(name = "created_at", nullable = false)
    private OffsetDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt;

    public boolean isActiveTemplate() {
        return isActive != null && isActive == 1;
    }
}
