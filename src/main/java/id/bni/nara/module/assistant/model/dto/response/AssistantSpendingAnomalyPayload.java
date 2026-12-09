package id.bni.nara.module.assistant.model.dto.response;

import id.bni.nara.module.gamification.model.dto.response.QuestItemDto;

import java.util.List;

public record AssistantSpendingAnomalyPayload(
        String kind,
        String periodLabel,
        String baselineLabel,
        long totalCurrentExpense,
        long totalBaselineExpense,
        double overallIncreasePct,
        List<SpendingAnomalyItemDto> anomalies,
        List<QuestItemDto> suggestedQuests
) implements AssistantPayload {}
