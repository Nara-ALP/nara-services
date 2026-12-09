package id.bni.nara.module.transfers.model.constants;

import lombok.Getter;

@Getter
public enum RecipientTabEnum {

    SAVED("saved"),
    RECENT("recent");

    private final String code;

    RecipientTabEnum(String code) {
        this.code = code;
    }

    public static RecipientTabEnum resolve(String tab) {
        if (tab == null || tab.isBlank() || SAVED.code.equalsIgnoreCase(tab.trim())) {
            return SAVED;
        }
        return RECENT;
    }
}
