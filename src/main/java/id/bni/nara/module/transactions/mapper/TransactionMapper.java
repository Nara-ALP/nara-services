package id.bni.nara.module.transactions.mapper;

import id.bni.nara.common.util.WibTimeUtil;
import id.bni.nara.module.accounts.model.entity.Account;
import id.bni.nara.module.transactions.model.constants.FundingSourceGroupEnum;
import id.bni.nara.module.transactions.model.constants.LedgerEntryStatusEnum;
import id.bni.nara.module.transactions.model.constants.TransactionDefaultEnum;
import id.bni.nara.module.transactions.model.constants.TransactionDirectionEnum;
import id.bni.nara.module.transactions.model.constants.TransactionMethodLabelEnum;
import id.bni.nara.module.transactions.model.dto.response.FundingSourceItemDto;
import id.bni.nara.module.transactions.model.dto.response.TransactionHistoryItemDto;
import id.bni.nara.module.transactions.repository.projection.TransactionHistoryProjection;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.OffsetDateTime;

@Component
public class TransactionMapper {

    public TransactionHistoryItemDto toTransactionHistoryItemDto(TransactionHistoryProjection projection) {
        if (projection == null) {
            return null;
        }
        OffsetDateTime createdAt = projection.getCreatedAt();
        LedgerEntryStatusEnum statusEnum = LedgerEntryStatusEnum.fromCodeOrDefault(
                projection.getStatus(),
                LedgerEntryStatusEnum.FAILED
        );
        String statusCode = projection.getStatus() != null ? projection.getStatus() : statusEnum.name();

        return new TransactionHistoryItemDto(
                TransactionDefaultEnum.ID_PREFIX.getValue() + projection.getLedgerEntryId(),
                projection.getAccountId(),
                WibTimeUtil.toIsoWib(createdAt),
                WibTimeUtil.formatDateGroupLabel(createdAt),
                projection.getDescription() != null
                        ? projection.getDescription()
                        : TransactionDefaultEnum.FALLBACK_TITLE.getValue(),
                projection.getMerchantName() != null
                        ? projection.getMerchantName()
                        : TransactionDefaultEnum.FALLBACK_SUBTITLE.getValue(),
                TransactionMethodLabelEnum.resolveLabel(projection.getMethodCode()),
                statusCode,
                statusEnum.getDisplayLabel(),
                TransactionDirectionEnum.fromEntryType(projection.getEntryType()).name(),
                normalizeAmount(projection.getAmount())
        );
    }

    public FundingSourceItemDto toFundingSourceItemDto(Account account) {
        if (account == null) {
            return null;
        }
        return new FundingSourceItemDto(
                account.getId(),
                FundingSourceGroupEnum.SAVINGS.name(),
                account.getProductName(),
                account.getAccountNumber()
        );
    }

    private BigDecimal normalizeAmount(BigDecimal rawAmount) {
        if (rawAmount == null) {
            return BigDecimal.ZERO;
        }
        BigDecimal stripped = rawAmount.stripTrailingZeros();
        return stripped.scale() <= 0 ? stripped.setScale(0, RoundingMode.UNNECESSARY) : stripped;
    }
}
