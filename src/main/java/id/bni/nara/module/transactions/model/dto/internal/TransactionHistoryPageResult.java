package id.bni.nara.module.transactions.model.dto.internal;

import id.bni.nara.common.api.Pagination;
import id.bni.nara.module.transactions.model.dto.response.TransactionHistoryDataDto;

public record TransactionHistoryPageResult(
        TransactionHistoryDataDto data,
        Pagination pagination
) {}
