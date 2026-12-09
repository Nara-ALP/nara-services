package id.bni.nara.module.transfers.repository.projection;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

public interface TransferReceiptProjection {

    String getRefId();

    BigDecimal getAmount();

    BigDecimal getFeeAmount();

    BigDecimal getTotalAmount();

    OffsetDateTime getCreatedAt();

    String getDestAccountHolderName();

    String getDestAccountNumber();

    String getBankName();

    String getProductName();

    String getSourceAccountNumber();

    BigDecimal getEffectiveBalance();
}
