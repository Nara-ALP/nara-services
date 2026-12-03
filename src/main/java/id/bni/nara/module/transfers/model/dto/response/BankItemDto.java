package id.bni.nara.module.transfers.model.dto.response;

public record BankItemDto(
        String bankCode,
        String bankName,
        String shortName,
        boolean supportsBiFast
) {
}
