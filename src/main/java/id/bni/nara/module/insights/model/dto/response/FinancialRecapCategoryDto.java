package id.bni.nara.module.insights.model.dto.response;

public record FinancialRecapCategoryDto(
        String code,
        String name,
        long amount,
        double percentage,
        int transactionCount,
        String color,
        String iconKey
) {
}
