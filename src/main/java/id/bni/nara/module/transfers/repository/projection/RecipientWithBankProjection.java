package id.bni.nara.module.transfers.repository.projection;

import java.time.OffsetDateTime;

public interface RecipientWithBankProjection {

    String getId();

    String getAliasName();

    String getAccountHolderName();

    String getBankCode();

    String getBankName();

    String getAccountNumber();

    Integer getIsSaved();

    Integer getIsFavorite();

    OffsetDateTime getLastTransferredAt();
}
