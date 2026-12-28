package id.bni.nara.module.transactions.service;

import id.bni.nara.module.transactions.model.constants.LedgerEntryStatusEnum;
import id.bni.nara.module.transactions.model.constants.LedgerEntryTypeEnum;
import id.bni.nara.module.transactions.model.dto.internal.DebitLedgerPostingCommand;
import id.bni.nara.module.transactions.model.entity.AccountLedgerEntry;
import id.bni.nara.module.transactions.repository.AccountLedgerEntryRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Public facade owned by {@code module.transactions} for recording ledger entries,
 * encapsulating {@link AccountLedgerEntryRepository} writes from transfer and top-up settlement flows.
 */
@Service
@RequiredArgsConstructor
public class LedgerPostingService {

    private final AccountLedgerEntryRepository accountLedgerEntryRepository;

    @Transactional
    public void postDebit(DebitLedgerPostingCommand command) {
        AccountLedgerEntry entry = AccountLedgerEntry.builder()
                .accountId(command.accountId())
                .transferId(command.transferId())
                .ewalletTopupId(command.ewalletTopupId())
                .entryType(LedgerEntryTypeEnum.DEBIT.name())
                .entryCode(command.entryCode().name())
                .categoryCode(command.categoryCode().name())
                .merchantName(command.merchantName())
                .description(command.description())
                .amount(command.amount())
                .balanceAfter(command.balanceAfter())
                .status(LedgerEntryStatusEnum.SUCCESS.name())
                .createdAt(command.createdAt())
                .build();
        accountLedgerEntryRepository.save(entry);
    }
}
