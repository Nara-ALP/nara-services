package id.bni.nara.module.transactions.model.constants;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

import java.util.Arrays;
import java.util.Locale;
import java.util.Set;

@Getter
@RequiredArgsConstructor
public enum TransactionMethodLabelEnum {

    TRANSFER("Transfer", Set.of("INTERNAL", "BI_FAST", "REALTIME_ONLINE", "TRANSFER")),
    EWALLET("E-Wallet", Set.of("EWALLET_TOPUP", "EWALLET")),
    QRIS("QRIS", Set.of("QRIS")),
    TAPCASH("TapCash Top-up", Set.of("TAPCASH")),
    VA("Virtual Account", Set.of("VA")),
    BILL("Bayar & Beli", Set.of("BILL")),
    LIFESTYLE("Lifestyle", Set.of("LIFESTYLE"));

    private final String label;
    private final Set<String> codes;

    public static String resolveLabel(String methodCode) {
        if (methodCode == null || methodCode.isBlank()) {
            return TransactionDefaultEnum.FALLBACK_TITLE.getValue();
        }
        String normalized = methodCode.trim().toUpperCase(Locale.ROOT);
        return Arrays.stream(values())
                .filter(entry -> entry.codes.contains(normalized))
                .map(TransactionMethodLabelEnum::getLabel)
                .findFirst()
                .orElse(methodCode);
    }

    public static Set<String> resolveFilterCodes(String rawMethodFilter) {
        if (rawMethodFilter == null || rawMethodFilter.isBlank()) {
            return Set.of();
        }
        String trimmed = rawMethodFilter.trim();
        String upper = trimmed.toUpperCase(Locale.ROOT);
        return Arrays.stream(values())
                .filter(entry -> entry.label.equalsIgnoreCase(trimmed) || entry.codes.contains(upper))
                .map(TransactionMethodLabelEnum::getCodes)
                .findFirst()
                .orElseGet(() -> Set.of(upper));
    }
}
