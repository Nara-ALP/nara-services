package id.bni.nara.module.transfers.model.constants;

import lombok.Getter;

@Getter
public enum TransferFlagEnum {

    INACTIVE(0),
    ACTIVE(1);

    private final int value;

    TransferFlagEnum(int value) {
        this.value = value;
    }
}
