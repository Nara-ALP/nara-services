package id.bni.nara.module.transfers.repository.projection;

import java.math.BigDecimal;

public interface TransferDraftStateProjection {

    String getId();

    String getUserId();

    String getRecipientId();

    String getSourceAccountId();

    String getDestBankCode();

    String getDestAccountNumber();

    String getDestAccountHolderName();

    BigDecimal getAmount();

    String getDraftState();

    String getBankName();

    Number getIsHomeBank();

    default boolean isHomeBankFlag() {
        return getIsHomeBank() != null && getIsHomeBank().intValue() == 1;
    }
}
