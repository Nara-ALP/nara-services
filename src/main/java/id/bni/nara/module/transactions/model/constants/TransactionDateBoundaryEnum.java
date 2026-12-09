package id.bni.nara.module.transactions.model.constants;

import id.bni.nara.common.util.WibTimeUtil;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

import java.time.LocalDate;
import java.time.OffsetDateTime;

@Getter
@RequiredArgsConstructor
public enum TransactionDateBoundaryEnum {

    SENTINEL_EPOCH(LocalDate.of(1970, 1, 1).atStartOfDay(WibTimeUtil.WIB_ZONE).toOffsetDateTime());

    private final OffsetDateTime value;
}
