package id.bni.nara.module.transfers.model.dto.response;

public record TransferReceiptDataDto(
        String refId,
        String status,
        String timestamp,
        String formattedTimestamp,
        long amount,
        long adminFee,
        long totalAmount,
        ReceiptRecipientDto recipient,
        ReceiptSourceAccountDto sourceAccount
) {
}
