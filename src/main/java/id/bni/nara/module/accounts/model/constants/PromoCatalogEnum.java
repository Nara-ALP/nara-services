package id.bni.nara.module.accounts.model.constants;

import lombok.Getter;

import java.util.Arrays;
import java.util.List;

@Getter
public enum PromoCatalogEnum {

    PRELOGIN_YEAR_END(
            PromoPlacementEnum.PRELOGIN,
            "prm_pre_01",
            PromoPeriodTypeEnum.CROSS_MONTH_TEN,
            "Selalu Ada Cara Baru Rayain Akhir Tahunmu",
            "QRIS & Kartu BNI",
            "Promo",
            null,
            "#E7F3B5"
    ),
    PRELOGIN_QRIS_CASHBACK(
            PromoPlacementEnum.PRELOGIN,
            "prm_pre_02",
            PromoPeriodTypeEnum.CURRENT_MONTH,
            "Cashback QRIS hingga Rp50.000",
            "Merchant Pilihan",
            "QRIS",
            null,
            "#DDF5EF"
    ),
    DASHBOARD_ST017(
            PromoPlacementEnum.DASHBOARD,
            "prm_dash_01",
            PromoPeriodTypeEnum.CURRENT_MONTH,
            "Beli ST017 Cashback s.d Rp15 Juta",
            "Investasi aman dijamin negara",
            "ST017",
            null,
            "#F7F8FA"
    ),
    DASHBOARD_JOUMPA_VIP(
            PromoPlacementEnum.DASHBOARD,
            "prm_dash_02",
            PromoPeriodTypeEnum.TWO_MONTH_WINDOW,
            "Joumpa Airport VIP Service",
            "Nikmati layanan bandara eksklusif",
            "Lifestyle",
            null,
            "#EEEAFB"
    );

    private final PromoPlacementEnum placement;
    private final String id;
    private final PromoPeriodTypeEnum periodType;
    private final String title;
    private final String subtitle;
    private final String tag;
    private final String imageUrl;
    private final String bgColor;

    PromoCatalogEnum(
            PromoPlacementEnum placement,
            String id,
            PromoPeriodTypeEnum periodType,
            String title,
            String subtitle,
            String tag,
            String imageUrl,
            String bgColor
    ) {
        this.placement = placement;
        this.id = id;
        this.periodType = periodType;
        this.title = title;
        this.subtitle = subtitle;
        this.tag = tag;
        this.imageUrl = imageUrl;
        this.bgColor = bgColor;
    }

    public static List<PromoCatalogEnum> findByPlacement(PromoPlacementEnum placement) {
        return Arrays.stream(values())
                .filter(item -> item.placement == placement)
                .toList();
    }
}
