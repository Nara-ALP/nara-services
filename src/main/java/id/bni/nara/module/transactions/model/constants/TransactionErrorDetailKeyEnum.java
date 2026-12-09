package id.bni.nara.module.transactions.model.constants;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

@Getter
@RequiredArgsConstructor
public enum TransactionErrorDetailKeyEnum {

    PERIOD_PRESET("periodPreset"),
    STATUS("status"),
    START_DATE("startDate"),
    END_DATE("endDate"),
    PAGE("page"),
    SIZE("size");

    private final String key;
}
