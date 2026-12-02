package id.bni.nara.common.util;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

public final class WibTimeUtil {

    public static final ZoneId WIB_ZONE = ZoneId.of("Asia/Jakarta");
    private static final Locale ID_LOCALE = Locale.forLanguageTag("id-ID");

    private static final DateTimeFormatter ISO_WIB = DateTimeFormatter.ISO_OFFSET_DATE_TIME;
    private static final DateTimeFormatter RECEIPT_FMT =
            DateTimeFormatter.ofPattern("d MMM yyyy '·' HH:mm:ss 'WIB'", ID_LOCALE);
    private static final DateTimeFormatter DATE_TIME_FMT =
            DateTimeFormatter.ofPattern("d MMM yyyy '·' HH:mm 'WIB'", ID_LOCALE);
    private static final DateTimeFormatter SHORT_DATE_FMT =
            DateTimeFormatter.ofPattern("d MMM yyyy", ID_LOCALE);
    private static final DateTimeFormatter FULL_DATE_GROUP_FMT =
            DateTimeFormatter.ofPattern("d MMMM yyyy", ID_LOCALE);
    private static final DateTimeFormatter MONTH_YEAR_FMT =
            DateTimeFormatter.ofPattern("MMMM yyyy", ID_LOCALE);
    private static final DateTimeFormatter REF_PREFIX_FMT =
            DateTimeFormatter.ofPattern("yyyyMMddHHmmss");

    private WibTimeUtil() {
    }

    public static OffsetDateTime nowWib() {
        return OffsetDateTime.now(WIB_ZONE);
    }

    public static OffsetDateTime toWib(Instant instant) {
        return instant == null ? null : OffsetDateTime.ofInstant(instant, WIB_ZONE);
    }

    public static String toIsoWib(OffsetDateTime dt) {
        return dt == null ? null : dt.atZoneSameInstant(WIB_ZONE).toOffsetDateTime().format(ISO_WIB);
    }

    public static String formatReceiptTimestamp(OffsetDateTime dt) {
        return dt.atZoneSameInstant(WIB_ZONE).format(RECEIPT_FMT);
    }

    public static String formatDateTimeWib(OffsetDateTime dt) {
        return dt.atZoneSameInstant(WIB_ZONE).format(DATE_TIME_FMT);
    }

    public static String formatShortDate(OffsetDateTime dt) {
        return dt.atZoneSameInstant(WIB_ZONE).format(SHORT_DATE_FMT);
    }

    public static String formatDateGroupLabel(OffsetDateTime dt) {
        return dt.atZoneSameInstant(WIB_ZONE).format(FULL_DATE_GROUP_FMT);
    }

    public static String currentPeriodYm() {
        return YearMonth.now(WIB_ZONE).toString();
    }

    public static String formatMonthLabel(String periodYm) {
        YearMonth ym = YearMonth.parse(periodYm);
        return ym.atDay(1).format(MONTH_YEAR_FMT);
    }

    public static String formatPeriodRangeLabel(String periodYm) {
        YearMonth ym = YearMonth.parse(periodYm);
        String start = ym.atDay(1).format(SHORT_DATE_FMT);
        String end = ym.atEndOfMonth().format(SHORT_DATE_FMT);
        return start + " - " + end;
    }

    public static String refPrefixNow() {
        return nowWib().format(REF_PREFIX_FMT);
    }
}
