package id.bni.nara.module.transfers.model.constants;

import lombok.Getter;

@Getter
public enum TransferIdPrefixEnum {

    RECIPIENT("rcp_"),
    DRAFT("drf_"),
    INQUIRY_TOKEN("inq_tok_"),
    INQUIRY_REF("INQ-"),
    TRANSFER("txf_"),
    SWITCH_REF("SW-");

    private final String prefix;

    TransferIdPrefixEnum(String prefix) {
        this.prefix = prefix;
    }
}
