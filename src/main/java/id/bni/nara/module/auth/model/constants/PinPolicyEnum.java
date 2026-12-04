package id.bni.nara.module.auth.model.constants;

import lombok.Getter;

@Getter
public enum PinPolicyEnum {

    MAX_FAILED_ATTEMPTS(3),
    LOCKOUT_MINUTES(15);

    private final int value;

    PinPolicyEnum(int value) {
        this.value = value;
    }
}
