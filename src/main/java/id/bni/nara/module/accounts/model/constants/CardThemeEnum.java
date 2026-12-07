package id.bni.nara.module.accounts.model.constants;

import lombok.Getter;

@Getter
public enum CardThemeEnum {

    ORANGE("orange"),
    TEAL("teal"),
    DARK("dark");

    private final String theme;

    CardThemeEnum(String theme) {
        this.theme = theme;
    }
}
