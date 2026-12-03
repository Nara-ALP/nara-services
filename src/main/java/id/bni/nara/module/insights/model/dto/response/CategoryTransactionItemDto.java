package id.bni.nara.module.insights.model.dto.response;

public record CategoryTransactionItemDto(
        String id,
        String accountId,
        String period,
        String date,
        String dateLabel,
        String type,
        String categoryCode,
        String categoryName,
        String title,
        String subtitle,
        String methodLabel,
        String status,
        long amount
) {
}
