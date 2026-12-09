package id.bni.nara.module.wrapped.model.dto.response;

public record RpgSummaryDto(
        int level, int xp, String financialClassTitle, String financialClassDescription,
        int unlockedBadgesCount, int totalBadgesCount, int pinnedBadgesCount, long totalVoucherSaved
) {}
