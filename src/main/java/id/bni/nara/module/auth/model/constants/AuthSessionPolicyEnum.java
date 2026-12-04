package id.bni.nara.module.auth.model.constants;

import lombok.Getter;

@Getter
public enum AuthSessionPolicyEnum {

    DEFAULT_REFRESH_EXP_DAYS(7L),
    MIN_BIOMETRIC_TOKEN_LENGTH(12L),
    REFRESH_TOKEN_BYTES(32L),
    SESSION_UUID_LENGTH(32L);

    private final long value;

    AuthSessionPolicyEnum(long value) {
        this.value = value;
    }

    public int asInt() {
        return Math.toIntExact(value);
    }
}
