package id.bni.nara.modules.accounts;

import java.util.List;

public final class AccountsDtos {

    private AccountsDtos() {
    }

    public record AccountItemDto(
            String id,
            String productName,
            String accountNumber,
            String maskedAccountNumber,
            boolean isPrimary,
            String currency,
            long effectiveBalance,
            String cardTheme
    ) {
    }

    public record EwalletSummaryItemDto(
            String providerCode,
            String providerName,
            boolean isLinked,
            Long balance
    ) {
    }

    public record PromoItemDto(
            String id,
            String periodLabel,
            String title,
            String subtitle,
            String tag,
            String imageUrl,
            String bgColor
    ) {
    }

    public record GrowthPortfolioDto(
            String categoryName,
            long totalValue,
            long growthAmount,
            double growthPercentage
    ) {
    }

    public record GrowthProductItemDto(
            String code,
            String eyebrow,
            String name,
            String partnerName,
            String badge,
            String description,
            boolean isAvailable,
            String unavailableTitle,
            String unavailableMessage
    ) {
    }

    public record GrowthOverviewDataDto(
            GrowthPortfolioDto portfolio,
            List<GrowthProductItemDto> products
    ) {
    }
}
