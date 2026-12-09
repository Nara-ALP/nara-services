package id.bni.nara.module.transactions.model.dto.response;

import java.math.BigDecimal;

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
        BigDecimal amount
) {}
