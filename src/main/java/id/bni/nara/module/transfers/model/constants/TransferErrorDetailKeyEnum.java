package id.bni.nara.module.transfers.model.constants;

import lombok.Getter;

@Getter
public enum TransferErrorDetailKeyEnum {

    REF_ID("refId"),
    EXPECTED_AMOUNT("expectedAmount"),
    REQUESTED_AMOUNT("requestedAmount"),
    REQUIRED_AMOUNT("requiredAmount"),
    AVAILABLE_BALANCE("availableBalance"),
    MIN_AMOUNT("minAmount"),
    MAX_AMOUNT("maxAmount"),
    DAILY_LIMIT("dailyLimit"),
    USED_TODAY("usedToday");

    private final String key;

    TransferErrorDetailKeyEnum(String key) {
        this.key = key;
    }
}
