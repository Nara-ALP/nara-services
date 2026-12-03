package id.bni.nara.module.insights.model.dto.response;

import java.util.List;

public record FinancialRecapDataDto(
        String period,
        String periodLabel,
        String accountFilterLabel,
        long totalIncome,
        long totalExpense,
        long netDifference,
        String activeType,
        List<FinancialRecapCategoryDto> categories
) {
}
