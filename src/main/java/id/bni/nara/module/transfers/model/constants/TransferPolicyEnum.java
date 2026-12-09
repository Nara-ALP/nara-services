package id.bni.nara.module.transfers.model.constants;

import lombok.Getter;

@Getter
public enum TransferPolicyEnum {

    MAX_SAVED_RECIPIENTS(250),
    DRAFT_TTL_MINUTES(5),
    MAX_ALIAS_LENGTH(25);

    private final int value;

    TransferPolicyEnum(int value) {
        this.value = value;
    }
}
