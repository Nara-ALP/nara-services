package id.bni.nara.module.transfers.model.dto.response;

import java.math.BigDecimal;

public record TransferReceiptDataDto(
        String refId,
        String status,
        String timestamp,
        String formattedTimestamp,
        BigDecimal amount,
        BigDecimal adminFee,
        BigDecimal totalAmount,
        ReceiptRecipientDto recipient,
        ReceiptSourceAccountDto sourceAccount
) {
}
