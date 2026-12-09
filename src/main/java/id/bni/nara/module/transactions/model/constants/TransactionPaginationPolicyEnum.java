package id.bni.nara.module.transactions.model.constants;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

@Getter
@RequiredArgsConstructor
public enum TransactionPaginationPolicyEnum {

    DEFAULT_PAGE(0),
    DEFAULT_SIZE(50),
    MIN_SIZE(1),
    MAX_SIZE(200);

    private final int value;
}
