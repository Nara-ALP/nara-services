package id.bni.nara.module.transfers.model.constants;

import lombok.Getter;

@Getter
public enum TransferPurposeEnum {

    OTHERS("Lainnya"),
    TRANSFER_OF_WEALTH("Pemindahan Dana"),
    PURCHASE("Pembelian Barang/Jasa");

    private final String label;

    TransferPurposeEnum(String label) {
        this.label = label;
    }

    public static String resolveCodeOrDefault(String raw) {
        return (raw != null && !raw.isBlank()) ? raw.trim().toUpperCase() : OTHERS.name();
    }
}
