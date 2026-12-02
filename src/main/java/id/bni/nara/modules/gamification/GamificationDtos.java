package id.bni.nara.modules.gamification;

import java.util.List;

public final class GamificationDtos {

    private GamificationDtos() {
    }

    public record FinancialClassDto(
            String code,
            String title,
            String description
    ) {
    }

    public record AssistantRpgProfileDto(
            int level,
            int xp,
            int nextLevelXp,
            int streakDays,
            List<String> pinnedBadgeIds,
            FinancialClassDto financialClass
    ) {
    }

    public record QuestItemDto(
            String id,
            String categoryCode,
            String title,
            String description,
            long targetLimit,
            long currentSpend,
            int remainingDays,
            String rewardBadgeTitle,
            String rewardVoucherTitle,
            long rewardDiscountAmount,
            String status,
            String questType,
            Integer targetCount,
            Integer currentCount
    ) {
    }

    public record BadgeItemDto(
            String id,
            String title,
            String description,
            String iconKey,
            String tier,
            String category,
            int progressCurrent,
            int progressTarget,
            boolean unlocked,
            String unlockedAtLabel
    ) {
    }

    public record VoucherItemDto(
            String id,
            String title,
            String merchantScope,
            long discountAmount,
            String expiryLabel,
            String status
    ) {
    }

    public record RewardsWalletDataDto(
            AssistantRpgProfileDto profile,
            List<QuestItemDto> quests,
            List<BadgeItemDto> badges,
            List<VoucherItemDto> vouchers
    ) {
    }

    public record UpdatePinnedBadgesRequest(
            List<String> pinnedBadgeIds
    ) {
    }
}
