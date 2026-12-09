package id.bni.nara.module.accounts.model.dto.response;

import java.util.List;

public record GrowthOverviewDataDto(
        GrowthPortfolioDto portfolio,
        List<GrowthProductItemDto> products
) {
}
