package id.bni.nara.module.admin.model.dto.response;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.util.List;

/**
 * Original fields (totalUsers ... topCategories) are unchanged and always all-time.
 * Fields from {@code period} onward were added for the Web Admin dashboard; transactionVolume,
 * transactionCount, volumeByCategory and quests.claimed follow the optional {@code ?period=} window
 * (all-time when omitted). customerGrowthPct is only present when a period is given.
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record AdminOverviewDto(
        int totalUsers, int activeUsers, int lockedUsers,
        int totalSuccessTransactions, long totalTransactionVolume,
        int totalQuests, int claimedQuests,
        List<CategoryVolumeDto> topCategories,
        // ---- added for Web Admin (additive) ----
        String period,
        int totalCustomers,
        Double customerGrowthPct,
        LockedAccountsDto lockedAccounts,
        long transactionVolume,
        int transactionCount,
        QuestOverviewDto quests,
        List<CategoryAmountDto> volumeByCategory,
        MasterDataCountDto masterData,
        int newCatalogItemsToday
) {}
