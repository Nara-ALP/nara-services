package id.bni.nara.module.admin.model.constants;

import id.bni.nara.common.util.WibTimeUtil;
import id.bni.nara.module.admin.support.AdminSupport;

import java.time.OffsetDateTime;
import java.util.Locale;

/**
 * Optional dashboard period window used by Web Admin analytics endpoints ({@code ?period=}).
 */
public enum AdminAnalyticsPeriodEnum {
    TODAY,
    LAST_7_DAYS,
    LAST_30_DAYS;

    public static AdminAnalyticsPeriodEnum parse(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        try {
            return valueOf(raw.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            throw AdminSupport.invalid("period", "Period hanya TODAY, LAST_7_DAYS, atau LAST_30_DAYS.");
        }
    }

    public OffsetDateTime windowStart(OffsetDateTime now) {
        return switch (this) {
            case TODAY -> now.toLocalDate().atStartOfDay(WibTimeUtil.WIB_ZONE).toOffsetDateTime();
            case LAST_7_DAYS -> now.minusDays(7);
            case LAST_30_DAYS -> now.minusDays(30);
        };
    }
}
