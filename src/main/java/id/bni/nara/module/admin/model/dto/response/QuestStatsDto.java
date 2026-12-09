package id.bni.nara.module.admin.model.dto.response;

/** offered = total delivered to customers; active = currently ACTIVE; claimed = CLAIMED. */
public record QuestStatsDto(int offered, int active, int claimed) {}
