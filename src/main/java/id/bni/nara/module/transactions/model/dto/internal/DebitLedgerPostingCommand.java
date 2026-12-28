package id.bni.nara.module.transactions.model.dto.internal;

import id.bni.nara.module.transactions.model.constants.LedgerCategoryCodeEnum;
import id.bni.nara.module.transactions.model.constants.LedgerEntryCodeEnum;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

/**
 * Internal command DTO for posting a settled debit entry into {@code ACCOUNT_LEDGER_ENTRIES}.
 */
public record DebitLedgerPostingCommand(
        String accountId,
        String transferId,
        String ewalletTopupId,
        LedgerEntryCodeEnum entryCode,
        LedgerCategoryCodeEnum categoryCode,
        String merchantName,
        String description,
        BigDecimal amount,
        BigDecimal balanceAfter,
        OffsetDateTime createdAt
) {
}
