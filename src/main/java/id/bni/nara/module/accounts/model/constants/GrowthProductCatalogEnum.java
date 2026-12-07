package id.bni.nara.module.accounts.model.constants;

import lombok.Getter;

@Getter
public enum GrowthProductCatalogEnum {

    LIFE_GOALS(
            "Nabung otomatis",
            "Life Goals",
            null,
            "Cashback",
            "Capai impianmu dengan diproteksi asuransi.",
            false,
            "Life Goals lagi tidak tersedia",
            "Kamu bisa kembali setelah jam 02.00 WIB untuk mengakses fitur Life Goals."
    ),
    DEPOSITO(
            "Bunga menarik",
            "Deposito",
            null,
            null,
            "Banyak opsi mata uang, bunga sampai 4% p.a.",
            false,
            "Deposito lagi tidak tersedia",
            "Kamu bisa kembali lagi setelah 02.00 WIB untuk buka atau cairin Deposito."
    ),
    REKSA_DANA(
            "Banyak pilihan",
            "Reksa Dana",
            null,
            null,
            "Dikelola oleh profesional, mulai dari Rp10.000.",
            true,
            null,
            null
    ),
    OBLIGASI_SUKUK(
            "Dijamin negara",
            "Obligasi/Sukuk",
            null,
            null,
            "Untuk passive income, mulai dari Rp1.000.000.",
            true,
            null,
            null
    ),
    EMAS(
            "Jaga nilai asetmu",
            "Emas",
            "Pegadaian",
            null,
            "Lindungi asetmu dengan investasi emas terpercaya.",
            true,
            null,
            null
    );

    private final String eyebrow;
    private final String name;
    private final String partnerName;
    private final String badge;
    private final String description;
    private final boolean available;
    private final String unavailableTitle;
    private final String unavailableMessage;

    GrowthProductCatalogEnum(
            String eyebrow,
            String name,
            String partnerName,
            String badge,
            String description,
            boolean available,
            String unavailableTitle,
            String unavailableMessage
    ) {
        this.eyebrow = eyebrow;
        this.name = name;
        this.partnerName = partnerName;
        this.badge = badge;
        this.description = description;
        this.available = available;
        this.unavailableTitle = unavailableTitle;
        this.unavailableMessage = unavailableMessage;
    }
}
