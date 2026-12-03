package id.bni.nara.module.transactions.model.dto.response;

public record TransactionHistoryItemDto(
        String id,
        String accountId,
        String date,
        String dateGroupLabel,
        String title,
        String subtitle,
        String methodLabel,
        String status,
        String statusLabel,
        String type,
        long amount
) {}
