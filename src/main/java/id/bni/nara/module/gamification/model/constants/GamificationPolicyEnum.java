package id.bni.nara.module.gamification.model.constants;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/**
 * Policy constants and defaults for the gamification module (anti-hardcode per team conventions).
 */
@Getter
@RequiredArgsConstructor
public enum GamificationPolicyEnum {

    QUEST_CLAIM_XP(150),
    BADGE_UNLOCK_XP(25),
    LEVEL_UP_XP_STEP(150),
    DEFAULT_LEVEL(1),
    DEFAULT_NEXT_LEVEL_XP(200),
    // shortcut: streak caps at this many days, widen the window if longer streaks ever matter
    STREAK_LOOKBACK_DAYS(60),
    VOUCHER_VALIDITY_DAYS(30),
    MAX_PINNED_BADGES(3);

    public static final String VOUCHER_ID_PREFIX = "vch_";
    public static final String DEFAULT_BADGE_TITLE = "Lencana Spesial";
    public static final String DEFAULT_MERCHANT_SCOPE = "Tenant Partner BNI & QRIS";
    public static final String FINANCIAL_CLASS_SAVER = "THE_SAVER";
    public static final String FINANCIAL_CLASS_STRATEGIST = "THE_STRATEGIST";

    private final int value;
}
