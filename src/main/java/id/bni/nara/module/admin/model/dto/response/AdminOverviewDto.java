package id.bni.nara.module.admin.model.dto.response;

import java.util.List;

public record AdminOverviewDto(
        int totalUsers, int activeUsers, int lockedUsers,
        int totalSuccessTransactions, long totalTransactionVolume,
        int totalQuests, int claimedQuests,
        List<CategoryVolumeDto> topCategories
) {}
