package id.bni.nara.module.accounts.model.dto.response;

public record EwalletSummaryItemDto(
        String providerCode,
        String providerName,
        boolean isLinked,
        Long balance
) {
}
