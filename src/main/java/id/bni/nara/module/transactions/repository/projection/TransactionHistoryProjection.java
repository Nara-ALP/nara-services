package id.bni.nara.module.transactions.repository.projection;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

public interface TransactionHistoryProjection {

    Long getLedgerEntryId();

    String getAccountId();

    String getEntryType();

    String getMerchantName();

    String getDescription();

    BigDecimal getAmount();

    String getStatus();

    OffsetDateTime getCreatedAt();

    String getMethodCode();
}
