package id.bni.nara.module.transfers.model.dto.response;

public record InquiryRecipientDto(
        String accountHolderName,
        String bankCode,
        String bankName,
        String accountNumber,
        String initials
) {
}
