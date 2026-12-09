package id.bni.nara.module.transfers.model.dto.response;

public record SaveRecipientDataDto(
        String id,
        String aliasName,
        String bankCode,
        String bankName,
        String accountNumber,
        boolean isSaved
) {
}
