package id.bni.nara.module.transfers.model.dto.response;

import java.math.BigDecimal;

public record ReceiptSourceAccountDto(
        String productName,
        String maskedAccountNumber,
        BigDecimal remainingBalance
) {
}
