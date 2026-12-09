package id.bni.nara.module.transfers.model.constants;

import lombok.Getter;

@Getter
public enum TransferDirectoryFallbackEnum {

    INVALID_ACCOUNT_NUMBER("0000000000"),
    DEFAULT_BANK_LABEL("BANK"),
    DEFAULT_HOLDER_PREFIX("NASABAH "),
    SEARCH_WILDCARD("%");

    private final String value;

    TransferDirectoryFallbackEnum(String value) {
        this.value = value;
    }

    public static String toContainsSearchPattern(String rawQuery) {
        if (rawQuery == null || rawQuery.isBlank()) {
            return SEARCH_WILDCARD.value;
        }
        return SEARCH_WILDCARD.value + rawQuery.trim().toLowerCase() + SEARCH_WILDCARD.value;
    }
}
