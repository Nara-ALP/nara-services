package id.bni.nara.module.accounts.model.constants;

import lombok.Getter;

import java.math.BigDecimal;

@Getter
public enum GrowthPortfolioCatalogEnum {

    DANA_PENSIUN(
            "Dana Pensiun",
            BigDecimal.valueOf(2_500_000L),
            BigDecimal.valueOf(12_500L),
            new BigDecimal("0.5")
    );

    private final String categoryName;
    private final BigDecimal totalValue;
    private final BigDecimal growthAmount;
    private final BigDecimal growthPercentage;

    GrowthPortfolioCatalogEnum(
            String categoryName,
            BigDecimal totalValue,
            BigDecimal growthAmount,
            BigDecimal growthPercentage
    ) {
        this.categoryName = categoryName;
        this.totalValue = totalValue;
        this.growthAmount = growthAmount;
        this.growthPercentage = growthPercentage;
    }
}
