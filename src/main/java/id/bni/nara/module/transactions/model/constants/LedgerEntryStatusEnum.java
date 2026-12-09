package id.bni.nara.module.transactions.model.constants;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

import java.util.Locale;
import java.util.Optional;

@Getter
@RequiredArgsConstructor
public enum LedgerEntryStatusEnum {

    PENDING("Diproses"),
    SUCCESS("Berhasil"),
    FAILED("Gagal");

    private final String displayLabel;

    public static Optional<LedgerEntryStatusEnum> fromCode(String rawCode) {
        if (rawCode == null || rawCode.isBlank()) {
            return Optional.empty();
        }
        try {
            return Optional.of(valueOf(rawCode.trim().toUpperCase(Locale.ROOT)));
        } catch (IllegalArgumentException ex) {
            return Optional.empty();
        }
    }

    public static LedgerEntryStatusEnum fromCodeOrDefault(String rawCode, LedgerEntryStatusEnum fallback) {
        return fromCode(rawCode).orElse(fallback);
    }
}
