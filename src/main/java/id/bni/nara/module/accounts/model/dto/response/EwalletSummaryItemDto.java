package id.bni.nara.module.accounts.model.dto.response;

import java.math.BigDecimal;

public record EwalletSummaryItemDto(
        String providerCode,
        String providerName,
        boolean isLinked,
        BigDecimal balance
) {
}
