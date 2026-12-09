package id.bni.nara.module.transfers.model.dto.response;

public record RecipientItemDto(
        String id,
        String aliasName,
        String accountHolderName,
        String initials,
        String bankCode,
        String bankName,
        String accountNumber,
        boolean isSaved,
        boolean isFavorite,
        String lastTransferredAt
) {
}
