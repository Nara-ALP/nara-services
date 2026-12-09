package id.bni.nara.module.transactions.model.constants;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

@Getter
@RequiredArgsConstructor
public enum TransactionDefaultEnum {

    ID_PREFIX("tx_"),
    FALLBACK_TITLE("Transaksi"),
    FALLBACK_SUBTITLE("-"),
    ALL_FILTER("ALL"),
    EMPTY_FILTER_SENTINEL("__NONE__"),
    CSV_DELIMITER(",");

    private final String value;
}
