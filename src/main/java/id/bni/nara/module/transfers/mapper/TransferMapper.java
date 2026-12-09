package id.bni.nara.module.transfers.mapper;

import id.bni.nara.common.util.AccountMaskingUtil;
import id.bni.nara.common.util.WibTimeUtil;
import id.bni.nara.module.accounts.model.entity.Account;
import id.bni.nara.module.transfers.model.constants.TransferFlagEnum;
import id.bni.nara.module.transfers.model.constants.TransferPurposeEnum;
import id.bni.nara.module.transfers.model.constants.TransferStatusEnum;
import id.bni.nara.module.transfers.model.dto.response.BankItemDto;
import id.bni.nara.module.transfers.model.dto.response.InquiryRecipientDto;
import id.bni.nara.module.transfers.model.dto.response.ReceiptRecipientDto;
import id.bni.nara.module.transfers.model.dto.response.ReceiptSourceAccountDto;
import id.bni.nara.module.transfers.model.dto.response.RecipientItemDto;
import id.bni.nara.module.transfers.model.dto.response.SaveRecipientDataDto;
import id.bni.nara.module.transfers.model.dto.response.TransferInquiryDataDto;
import id.bni.nara.module.transfers.model.dto.response.TransferMethodOptionDto;
import id.bni.nara.module.transfers.model.dto.response.TransferPurposeOptionDto;
import id.bni.nara.module.transfers.model.dto.response.TransferReceiptDataDto;
import id.bni.nara.module.transfers.model.entity.Bank;
import id.bni.nara.module.transfers.model.entity.Recipient;
import id.bni.nara.module.transfers.model.entity.TransferMethod;
import id.bni.nara.module.transfers.repository.projection.RecipientWithBankProjection;
import id.bni.nara.module.transfers.repository.projection.TransferReceiptProjection;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.Arrays;
import java.util.List;

@Component
public class TransferMapper {

    public BankItemDto toBankItemDto(Bank entity) {
        if (entity == null) {
            return null;
        }
        return new BankItemDto(
                entity.getBankCode(),
                entity.getBankName(),
                entity.getShortName(),
                entity.supportsBiFastTransfer()
        );
    }

    public RecipientItemDto toRecipientItemDto(RecipientWithBankProjection projection) {
        if (projection == null) {
            return null;
        }
        String holder = projection.getAccountHolderName();
        String alias = projection.getAliasName();
        int activeFlag = TransferFlagEnum.ACTIVE.getValue();
        return new RecipientItemDto(
                projection.getId(),
                alias != null ? alias : holder,
                holder,
                AccountMaskingUtil.extractInitials(holder),
                projection.getBankCode(),
                projection.getBankName(),
                projection.getAccountNumber(),
                projection.getIsSaved() != null && projection.getIsSaved() == activeFlag,
                projection.getIsFavorite() != null && projection.getIsFavorite() == activeFlag,
                WibTimeUtil.toIsoWib(projection.getLastTransferredAt())
        );
    }

    public SaveRecipientDataDto toSaveRecipientDataDto(Recipient entity, String bankShortName) {
        if (entity == null) {
            return null;
        }
        return new SaveRecipientDataDto(
                entity.getId(),
                entity.getAliasName(),
                entity.getBankCode(),
                bankShortName,
                entity.getAccountNumber(),
                entity.isSavedRecipient()
        );
    }

    public TransferMethodOptionDto toTransferMethodOptionDto(TransferMethod entity) {
        if (entity == null) {
            return null;
        }
        return new TransferMethodOptionDto(
                entity.getMethodCode(),
                entity.getMethodName(),
                entity.getFeeAmount() != null ? entity.getFeeAmount() : BigDecimal.ZERO
        );
    }

    public TransferPurposeOptionDto toTransferPurposeOptionDto(TransferPurposeEnum purpose) {
        if (purpose == null) {
            return null;
        }
        return new TransferPurposeOptionDto(purpose.name(), purpose.getLabel());
    }

    public TransferInquiryDataDto toTransferInquiryDataDto(
            String inquiryToken,
            OffsetDateTime expiresAt,
            String holderName,
            Bank bank,
            String accountNumber,
            List<TransferMethodOptionDto> availableMethods
    ) {
        List<TransferPurposeOptionDto> purposes = Arrays.stream(TransferPurposeEnum.values())
                .map(this::toTransferPurposeOptionDto)
                .toList();

        return new TransferInquiryDataDto(
                inquiryToken,
                WibTimeUtil.toIsoWib(expiresAt),
                new InquiryRecipientDto(
                        holderName,
                        bank.getBankCode(),
                        bank.getShortName(),
                        accountNumber,
                        AccountMaskingUtil.extractInitials(holderName)
                ),
                availableMethods,
                purposes
        );
    }

    public TransferReceiptDataDto toTransferReceiptDataDto(TransferReceiptProjection projection) {
        if (projection == null) {
            return null;
        }
        OffsetDateTime ts = projection.getCreatedAt() != null
                ? projection.getCreatedAt().atZoneSameInstant(WibTimeUtil.WIB_ZONE).toOffsetDateTime()
                : WibTimeUtil.nowWib();

        return new TransferReceiptDataDto(
                projection.getRefId(),
                TransferStatusEnum.SUCCESS.name(),
                WibTimeUtil.toIsoWib(ts),
                WibTimeUtil.formatReceiptTimestamp(ts),
                projection.getAmount() != null ? projection.getAmount() : BigDecimal.ZERO,
                projection.getFeeAmount() != null ? projection.getFeeAmount() : BigDecimal.ZERO,
                projection.getTotalAmount() != null ? projection.getTotalAmount() : BigDecimal.ZERO,
                new ReceiptRecipientDto(
                        projection.getDestAccountHolderName(),
                        projection.getBankName(),
                        projection.getDestAccountNumber(),
                        true
                ),
                new ReceiptSourceAccountDto(
                        projection.getProductName(),
                        AccountMaskingUtil.maskAccountNumber(projection.getSourceAccountNumber()),
                        projection.getEffectiveBalance() != null ? projection.getEffectiveBalance() : BigDecimal.ZERO
                )
        );
    }

    public TransferReceiptDataDto toTransferReceiptDataDto(
            String refId,
            OffsetDateTime executedAt,
            BigDecimal amount,
            BigDecimal adminFee,
            BigDecimal totalAmount,
            String destHolder,
            String destBankName,
            String destAccNum,
            boolean isSaved,
            Account sourceAccount,
            BigDecimal remainingBalance
    ) {
        return new TransferReceiptDataDto(
                refId,
                TransferStatusEnum.SUCCESS.name(),
                WibTimeUtil.toIsoWib(executedAt),
                WibTimeUtil.formatReceiptTimestamp(executedAt),
                amount,
                adminFee,
                totalAmount,
                new ReceiptRecipientDto(destHolder, destBankName, destAccNum, isSaved),
                new ReceiptSourceAccountDto(
                        sourceAccount.getProductName(),
                        AccountMaskingUtil.maskAccountNumber(sourceAccount.getAccountNumber()),
                        remainingBalance
                )
        );
    }
}
