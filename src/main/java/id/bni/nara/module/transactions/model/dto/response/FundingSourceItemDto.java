package id.bni.nara.module.transactions.model.dto.response;

public record FundingSourceItemDto(
        String id,
        String group,
        String productName,
        String displayNumber
) {}
