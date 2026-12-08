package id.bni.nara.module.admin.model.dto.response;

/**
 * publishedCount = quests newly delivered (OFFERED); skippedOptOutCount = active customers who turned off
 * quest personalization; alreadyReceivedCount = eligible customers that already got this template earlier.
 */
public record QuestPublishResultDto(int publishedCount, int skippedOptOutCount, int alreadyReceivedCount) {}
