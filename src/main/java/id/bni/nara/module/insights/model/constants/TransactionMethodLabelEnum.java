package id.bni.nara.module.insights.model.constants;

import lombok.Getter;

import java.util.Arrays;
import java.util.List;

/** Customer-facing label for a transaction's method_code. */
@Getter
public enum TransactionMethodLabelEnum {

    TRANSFER("Transfer", "INTERNAL", "BI_FAST", "REALTIME_ONLINE", "TRANSFER"),
    EWALLET("E-Wallet", "EWALLET_TOPUP", "EWALLET"),
    QRIS("QRIS", "QRIS"),
    TAPCASH("TapCash Top-up", "TAPCASH"),
    VA("Virtual Account", "VA"),
    BILL("Bayar & Beli", "BILL"),
    LIFESTYLE("Lifestyle", "LIFESTYLE");

    private static final String FALLBACK_LABEL = "Transaksi";

    private final String label;
    private final List<String> methodCodes;

    TransactionMethodLabelEnum(String label, String... methodCodes) {
        this.label = label;
        this.methodCodes = List.of(methodCodes);
    }

    /** Null → "Transaksi"; unknown codes are returned as-is. */
    public static String labelOf(String methodCode) {
        if (methodCode == null) {
            return FALLBACK_LABEL;
        }
        String upper = methodCode.toUpperCase();
        return Arrays.stream(values())
                .filter(item -> item.methodCodes.contains(upper))
                .map(TransactionMethodLabelEnum::getLabel)
                .findFirst()
                .orElse(methodCode);
    }
}
