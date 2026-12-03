package id.bni.nara.module.accounts.model.dto.response;

public record AccountItemDto(
        String id,
        String productName,
        String accountNumber,
        String maskedAccountNumber,
        boolean isPrimary,
        String currency,
        long effectiveBalance,
        String cardTheme
) {
}
