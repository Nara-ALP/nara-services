package id.bni.nara.module.transfers.model.constants;

import lombok.Getter;

@Getter
public enum TransferLedgerDescriptionEnum {

    TRANSFER("Transfer"),
    ADMIN_FEE("Biaya Admin"),
    FEE_MERCHANT_SUFFIX(" TRANSFER FEE"),
    MERCHANT_SEPARATOR(" · ");

    private final String value;

    TransferLedgerDescriptionEnum(String value) {
        this.value = value;
    }
}
