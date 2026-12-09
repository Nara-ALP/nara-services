package id.bni.nara.module.insights.model.constants;

import lombok.Getter;

@Getter
public enum InsightHighlightCatalogEnum {

    LIFE_GOALS(
            "ins_life_goals_01",
            "Banyak yang udah mulai nabung di Life Goals loh!",
            "Mulai nabung otomatis di Life Goals, bunga hingga 2,70%.",
            "Dengan nabung rutin di Life Goals, kamu bisa pastiin keuanganmu teralokasi dengan baik. Selangkah lebih dekat untuk jadiin maumu!\n\nMulai nabung otomatis di Life Goals, bunga hingga 2,70%.",
            null,
            "Buat Life Goals",
            "GROWTH_LIFE_GOALS"
    );

    /** Highlight currently shown to every customer. */
    public static final InsightHighlightCatalogEnum ACTIVE = LIFE_GOALS;

    private final String id;
    private final String title;
    private final String shortDescription;
    private final String fullContent;
    private final String imageUrl;
    private final String ctaLabel;
    private final String ctaTarget;

    InsightHighlightCatalogEnum(
            String id,
            String title,
            String shortDescription,
            String fullContent,
            String imageUrl,
            String ctaLabel,
            String ctaTarget
    ) {
        this.id = id;
        this.title = title;
        this.shortDescription = shortDescription;
        this.fullContent = fullContent;
        this.imageUrl = imageUrl;
        this.ctaLabel = ctaLabel;
        this.ctaTarget = ctaTarget;
    }
}
