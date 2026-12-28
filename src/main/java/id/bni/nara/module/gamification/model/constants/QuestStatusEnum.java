package id.bni.nara.module.gamification.model.constants;

/**
 * Quest lifecycle states. {@link #EXPIRED} is derived from {@code expires_at} on read
 * because the database status CHECK constraint does not persist it.
 */
public enum QuestStatusEnum {
    OFFERED,
    ACTIVE,
    COMPLETED,
    CLAIMED,
    EXPIRED
}
