package id.bni.nara.module.accounts.model.constants;

import lombok.Getter;

@Getter
public enum PromoPlacementEnum {

    PRELOGIN(PromoPlacementEnum.PRELOGIN_CODE),
    DASHBOARD(PromoPlacementEnum.DASHBOARD_CODE);

    public static final String PRELOGIN_CODE = "prelogin";
    public static final String DASHBOARD_CODE = "dashboard";

    private final String code;

    PromoPlacementEnum(String code) {
        this.code = code;
    }

    public static PromoPlacementEnum from(String placement) {
        return PRELOGIN.code.equalsIgnoreCase(placement) ? PRELOGIN : DASHBOARD;
    }
}
