package id.bni.nara.module.accounts.model.dto.response;

import java.math.BigDecimal;

public record AccountItemDto(
        String id,
        String productName,
        String accountNumber,
        String maskedAccountNumber,
        boolean isPrimary,
        String currency,
        BigDecimal effectiveBalance,
        String cardTheme
) {
}
