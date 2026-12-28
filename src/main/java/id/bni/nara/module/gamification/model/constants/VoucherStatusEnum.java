package id.bni.nara.module.gamification.model.constants;

/**
 * Voucher lifecycle states. {@link #EXPIRED} is derived from {@code expires_at} on read.
 */
public enum VoucherStatusEnum {
    AVAILABLE,
    USED,
    EXPIRED
}
