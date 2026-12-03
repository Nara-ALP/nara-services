package id.bni.nara.module.transfers.model.dto.response;

public record ReceiptSourceAccountDto(
        String productName,
        String maskedAccountNumber,
        long remainingBalance
) {
}
