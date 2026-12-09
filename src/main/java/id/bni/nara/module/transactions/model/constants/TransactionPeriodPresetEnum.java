package id.bni.nara.module.transactions.model.constants;

import java.util.Locale;
import java.util.Optional;

public enum TransactionPeriodPresetEnum {
    TODAY,
    LAST_7_DAYS,
    LAST_30_DAYS,
    LAST_3_MONTHS,
    CUSTOM;

    public static Optional<TransactionPeriodPresetEnum> fromCode(String rawPreset) {
        if (rawPreset == null || rawPreset.isBlank()) {
            return Optional.empty();
        }
        try {
            return Optional.of(valueOf(rawPreset.trim().toUpperCase(Locale.ROOT)));
        } catch (IllegalArgumentException ex) {
            return Optional.empty();
        }
    }
}
