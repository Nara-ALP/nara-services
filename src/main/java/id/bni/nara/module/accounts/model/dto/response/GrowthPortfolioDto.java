package id.bni.nara.module.accounts.model.dto.response;

public record GrowthPortfolioDto(
        String categoryName,
        long totalValue,
        long growthAmount,
        double growthPercentage
) {
}
