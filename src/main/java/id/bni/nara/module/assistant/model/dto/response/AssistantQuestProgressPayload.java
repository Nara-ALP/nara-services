package id.bni.nara.module.assistant.model.dto.response;

import id.bni.nara.module.gamification.model.dto.response.QuestItemDto;

import java.util.List;

public record AssistantQuestProgressPayload(
        String kind,
        List<QuestItemDto> quests,
        int unlockedBadgeCount,
        int availableVoucherCount
) implements AssistantPayload {}
