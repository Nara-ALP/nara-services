package id.bni.nara.module.admin.model.dto.response;

public record QuestAdminDto(
        String id, String code, String title, String description, String questType, String categoryCode,
        Long targetLimit, Integer targetCount,
        String rewardBadgeCode, String rewardVoucherTitle, String rewardMerchantScope, Long rewardDiscountAmount,
        int durationDays, boolean isActive, String publishedAt, QuestStatsDto stats,
        String createdAt, String updatedAt
) {}
