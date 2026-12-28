package id.bni.nara.module.gamification.mapper;

import id.bni.nara.common.util.WibTimeUtil;
import id.bni.nara.module.gamification.model.constants.GamificationPolicyEnum;
import id.bni.nara.module.gamification.model.constants.QuestStatusEnum;
import id.bni.nara.module.gamification.model.constants.VoucherStatusEnum;
import id.bni.nara.module.gamification.model.dto.response.AssistantRpgProfileDto;
import id.bni.nara.module.gamification.model.dto.response.BadgeItemDto;
import id.bni.nara.module.gamification.model.dto.response.FinancialClassDto;
import id.bni.nara.module.gamification.model.dto.response.QuestItemDto;
import id.bni.nara.module.gamification.model.dto.response.VoucherItemDto;
import id.bni.nara.module.gamification.model.entity.RpgProfile;
import id.bni.nara.module.gamification.model.entity.UserBadge;
import id.bni.nara.module.gamification.model.entity.UserQuest;
import id.bni.nara.module.gamification.model.entity.UserVoucher;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;

/**
 * Pure DTO mapper for the gamification module (extracted from GamificationService per SRP).
 */
@Component
@RequiredArgsConstructor
public class GamificationMapper {

    private final ObjectMapper objectMapper;

    public QuestItemDto toQuestDto(
            UserQuest quest,
            Map<String, String> badgeTitleByCode,
            OffsetDateTime now,
            boolean claimable,
            boolean expired
    ) {
        OffsetDateTime exp = quest.getExpiresAt();
        int remDays = exp != null ? (int) Math.max(0, ChronoUnit.DAYS.between(now, exp)) : 0;
        String badgeTitle = quest.getRewardBadgeCode() != null
                ? badgeTitleByCode.getOrDefault(quest.getRewardBadgeCode(), GamificationPolicyEnum.DEFAULT_BADGE_TITLE)
                : GamificationPolicyEnum.DEFAULT_BADGE_TITLE;
        String status = !claimable && !QuestStatusEnum.CLAIMED.name().equals(quest.getStatus()) && expired
                ? QuestStatusEnum.EXPIRED.name()
                : quest.getStatus();
        return new QuestItemDto(
                quest.getId(),
                quest.getCategoryCode(),
                quest.getTitle(),
                quest.getDescription() != null ? quest.getDescription() : quest.getTitle(),
                toLong(quest.getTargetLimit()),
                toLong(quest.getCurrentSpend()),
                remDays,
                badgeTitle,
                quest.getRewardVoucherTitle(),
                toLong(quest.getRewardDiscountAmount()),
                status,
                quest.getQuestType(),
                quest.getTargetCount(),
                quest.getCurrentCount() != null ? quest.getCurrentCount() : 0,
                claimable
        );
    }

    public BadgeItemDto toBadgeDto(UserBadge badge) {
        return new BadgeItemDto(
                badge.getId(),
                badge.getTitle(),
                badge.getDescription() != null ? badge.getDescription() : "",
                badge.getIconKey(),
                badge.getTier(),
                badge.getCategory(),
                toInt(badge.getProgressCurrent()),
                toInt(badge.getProgressTarget()),
                badge.isUnlockedBadge(),
                badge.getUnlockedAt() != null ? WibTimeUtil.formatShortDate(badge.getUnlockedAt()) : null
        );
    }

    public VoucherItemDto toVoucherDto(UserVoucher voucher) {
        OffsetDateTime exp = voucher.getExpiresAt();
        boolean expired = VoucherStatusEnum.AVAILABLE.name().equals(voucher.getStatus())
                && exp != null
                && !WibTimeUtil.nowWib().isBefore(exp);
        return new VoucherItemDto(
                voucher.getId(),
                voucher.getTitle(),
                voucher.getMerchantScope(),
                toLong(voucher.getDiscountAmount()),
                exp != null ? (expired ? "Kedaluwarsa " : "Berlaku s.d. ") + WibTimeUtil.formatShortDate(exp) : "Berlaku",
                expired ? VoucherStatusEnum.EXPIRED.name() : voucher.getStatus()
        );
    }

    public AssistantRpgProfileDto toDefaultRpgProfileDto() {
        return new AssistantRpgProfileDto(
                GamificationPolicyEnum.DEFAULT_LEVEL.getValue(),
                0,
                GamificationPolicyEnum.DEFAULT_NEXT_LEVEL_XP.getValue(),
                0,
                List.of(),
                new FinancialClassDto(
                        GamificationPolicyEnum.FINANCIAL_CLASS_STRATEGIST,
                        "The Strategist",
                        "Aktif menjaga keseimbangan transaksi harian dan menyisihkan aset."
                )
        );
    }

    public AssistantRpgProfileDto toRpgProfileDto(RpgProfile profile, int streak) {
        List<String> pinned = List.of();
        if (profile.getPinnedBadgeIdsJson() != null) {
            try {
                pinned = objectMapper.readValue(profile.getPinnedBadgeIdsJson(), new TypeReference<>() {});
            } catch (Exception ignored) {
                pinned = List.of();
            }
        }
        return new AssistantRpgProfileDto(
                toInt(profile.getRpgLevel()),
                toInt(profile.getXp()),
                toInt(profile.getNextLevelXp()),
                streak,
                pinned,
                financialClassMeta(String.valueOf(profile.getFinancialClassCode()))
        );
    }

    private FinancialClassDto financialClassMeta(String code) {
        if (GamificationPolicyEnum.FINANCIAL_CLASS_SAVER.equals(code)) {
            return new FinancialClassDto(code, "The Saver", "Konsisten menahan jajan harian dan menjaga batas hemat.");
        }
        return new FinancialClassDto(
                GamificationPolicyEnum.FINANCIAL_CLASS_STRATEGIST,
                "The Strategist",
                "Aktif menjaga keseimbangan transaksi harian dan menyisihkan aset Dana Pensiun."
        );
    }

    public static long toLong(BigDecimal val) {
        return val == null ? 0L : val.longValue();
    }

    public static int toInt(Integer val) {
        return val == null ? 0 : val;
    }
}
