package id.bni.nara.module.transactions.model.dto.internal;

import java.time.OffsetDateTime;

public record TransactionDateRange(
        OffsetDateTime startInclusive,
        OffsetDateTime endExclusive
) {

    public static TransactionDateRange unbounded() {
        return new TransactionDateRange(null, null);
    }

    public boolean hasStart() {
        return startInclusive != null;
    }

    public boolean hasEnd() {
        return endExclusive != null;
    }
}
