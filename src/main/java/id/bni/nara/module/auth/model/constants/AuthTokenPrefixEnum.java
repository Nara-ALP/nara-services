package id.bni.nara.module.auth.model.constants;

import lombok.Getter;

@Getter
public enum AuthTokenPrefixEnum {

    SESSION_ID("ses_");

    private final String prefix;

    AuthTokenPrefixEnum(String prefix) {
        this.prefix = prefix;
    }
}
