package id.bni.nara.module.transfers.model.constants;

import java.util.Arrays;

public enum TransferDraftStateEnum {
    ACTIVE,
    USED,
    EXPIRED,
    CANCELLED;

    public static TransferDraftStateEnum from(String raw) {
        if (raw == null) {
            return EXPIRED;
        }
        return Arrays.stream(values())
                .filter(state -> state.name().equalsIgnoreCase(raw.trim()))
                .findFirst()
                .orElse(EXPIRED);
    }
}
