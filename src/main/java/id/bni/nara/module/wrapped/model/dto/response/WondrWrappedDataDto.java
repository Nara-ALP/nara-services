package id.bni.nara.module.wrapped.model.dto.response;

public record WondrWrappedDataDto(
        String period,
        String periodLabel,
        int activeDaysCount,
        int totalTransactionsCount,
        TopCategoryDto topCategory,
        TopMerchantDto topMerchant,
        PeakHourPatternDto peakHourPattern,
        TopPartnerDto topPartner,
        RpgSummaryDto rpgSummary,
        String personalityTagline
) {}
