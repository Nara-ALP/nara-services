package id.bni.nara.module.transfers.model.dto.response;

public record ReceiptRecipientDto(
        String accountHolderName,
        String bankName,
        String accountNumber,
        boolean isSaved
) {
}
