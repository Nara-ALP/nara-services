package id.bni.nara.module.transfers.service;

import id.bni.nara.module.transactions.model.constants.LedgerCategoryCodeEnum;
import id.bni.nara.module.transactions.model.constants.LedgerEntryCodeEnum;
import id.bni.nara.module.transactions.model.constants.LedgerEntryStatusEnum;
import id.bni.nara.module.transactions.model.constants.LedgerEntryTypeEnum;
import id.bni.nara.module.transactions.model.entity.AccountLedgerEntry;
import id.bni.nara.module.transactions.repository.AccountLedgerEntryRepository;
import id.bni.nara.module.transfers.model.constants.TransferHistoryStepEnum;
import id.bni.nara.module.transfers.model.constants.TransferLedgerDescriptionEnum;
import id.bni.nara.module.transfers.model.entity.TransferStatusHistory;
import id.bni.nara.module.transfers.repository.TransferStatusHistoryRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

@Slf4j
@Service
@RequiredArgsConstructor
public class TransferLedgerService {

    private final TransferStatusHistoryRepository transferStatusHistoryRepository;
    private final AccountLedgerEntryRepository accountLedgerEntryRepository;

    @Transactional
    public void recordStatusHistories(String transferId, OffsetDateTime executedAt) {
        for (TransferHistoryStepEnum step : TransferHistoryStepEnum.values()) {
            TransferStatusHistory history = TransferStatusHistory.builder()
                    .transferId(transferId)
                    .fromStatus(step.getFromStatus())
                    .toStatus(step.getToStatus())
                    .detail(step.getDetail())
                    .changedBy(step.getChangedBy())
                    .createdAt(executedAt)
                    .build();
            transferStatusHistoryRepository.save(history);
        }
    }

    @Transactional
    public void recordTransferLedgerEntries(
            String sourceAccountId,
            String transferId,
            String methodCode,
            String destinationBankName,
            String destinationHolderName,
            BigDecimal transferAmount,
            BigDecimal adminFee,
            BigDecimal balanceAfterTotal,
            OffsetDateTime executedAt
    ) {
        String merchantLabel = destinationBankName
                + TransferLedgerDescriptionEnum.MERCHANT_SEPARATOR.getValue()
                + destinationHolderName;

        saveDebitLedgerEntry(
                sourceAccountId,
                transferId,
                LedgerEntryCodeEnum.TRANSFER,
                LedgerCategoryCodeEnum.OUTGOING_TRANSFER,
                merchantLabel,
                TransferLedgerDescriptionEnum.TRANSFER.getValue(),
                transferAmount,
                balanceAfterTotal.add(adminFee),
                executedAt
        );

        if (adminFee.compareTo(BigDecimal.ZERO) > 0) {
            saveDebitLedgerEntry(
                    sourceAccountId,
                    transferId,
                    LedgerEntryCodeEnum.FEE,
                    LedgerCategoryCodeEnum.FEE,
                    methodCode + TransferLedgerDescriptionEnum.FEE_MERCHANT_SUFFIX.getValue(),
                    TransferLedgerDescriptionEnum.ADMIN_FEE.getValue(),
                    adminFee,
                    balanceAfterTotal,
                    executedAt
            );
        }
    }

    private void saveDebitLedgerEntry(
            String accountId,
            String transferId,
            LedgerEntryCodeEnum entryCode,
            LedgerCategoryCodeEnum categoryCode,
            String merchantName,
            String description,
            BigDecimal amount,
            BigDecimal balanceAfter,
            OffsetDateTime createdAt
    ) {
        AccountLedgerEntry entry = AccountLedgerEntry.builder()
                .accountId(accountId)
                .transferId(transferId)
                .entryType(LedgerEntryTypeEnum.DEBIT.name())
                .entryCode(entryCode.name())
                .categoryCode(categoryCode.name())
                .merchantName(merchantName)
                .description(description)
                .amount(amount)
                .balanceAfter(balanceAfter)
                .status(LedgerEntryStatusEnum.SUCCESS.name())
                .createdAt(createdAt)
                .build();
        accountLedgerEntryRepository.save(entry);
    }
}
