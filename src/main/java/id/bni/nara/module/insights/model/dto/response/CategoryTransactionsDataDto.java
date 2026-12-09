package id.bni.nara.module.insights.model.dto.response;

import java.util.List;

public record CategoryTransactionsDataDto(
        String categoryCode,
        String categoryName,
        String iconKey,
        String color,
        String periodLabel,
        long totalAmount,
        int transactionCount,
        List<CategoryTransactionItemDto> items
) {
}
