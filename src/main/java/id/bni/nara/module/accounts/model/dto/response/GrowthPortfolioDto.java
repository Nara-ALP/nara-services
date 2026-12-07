package id.bni.nara.module.accounts.model.dto.response;

import java.math.BigDecimal;

public record GrowthPortfolioDto(
        String categoryName,
        BigDecimal totalValue,
        BigDecimal growthAmount,
        BigDecimal growthPercentage
) {
}
