package id.bni.nara.module.transactions.model.dto.response;

import java.util.List;

public record TransactionHistoryDataDto(
        List<TransactionHistoryItemDto> items,
        List<FundingSourceItemDto> availableSources
) {}
