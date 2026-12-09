package id.bni.nara.module.wrapped.model.constants;

import lombok.Getter;

/** Time-of-day bucket (WIB) for the "jam sibuk" Wrapped slide. Hours outside 06:00–17:59 fall into NIGHT. */
@Getter
public enum PeakHourBucketEnum {

    MORNING(6, 12, "Pagi (06:00–11:59 WIB)",
            "Pagi Produktif!", "Kamu paling aktif bertransaksi di pagi hari sebelum sibuk."),
    NOON(12, 15, "Siang (12:00–14:59 WIB)",
            "Siangmu Penuh Gerak!", "Jam makan siang jadi waktu andalanmu bertransaksi dengan cepat."),
    AFTERNOON(15, 18, "Sore (15:00–17:59 WIB)",
            "Sore Penuh Aksi!", "Jam pulang kerja jadi waktu andalan transaksimu."),
    NIGHT(18, 24, "Malam (18:00–23:59 WIB)",
            "Malam Santai & Terencana!", "Sebagian besar transfer dan jajanmu terjadi di malam hari.");

    /** Used when the month has no transactions. */
    public static final PeakHourBucketEnum DEFAULT = NOON;

    private final int startHourInclusive;
    private final int endHourExclusive;
    private final String windowLabel;
    private final String headline;
    private final String insightCopy;

    PeakHourBucketEnum(int startHourInclusive, int endHourExclusive, String windowLabel, String headline, String insightCopy) {
        this.startHourInclusive = startHourInclusive;
        this.endHourExclusive = endHourExclusive;
        this.windowLabel = windowLabel;
        this.headline = headline;
        this.insightCopy = insightCopy;
    }

    public static PeakHourBucketEnum fromHour(int hour) {
        for (PeakHourBucketEnum bucket : values()) {
            if (bucket != NIGHT && hour >= bucket.startHourInclusive && hour < bucket.endHourExclusive) {
                return bucket;
            }
        }
        return NIGHT;
    }
}
