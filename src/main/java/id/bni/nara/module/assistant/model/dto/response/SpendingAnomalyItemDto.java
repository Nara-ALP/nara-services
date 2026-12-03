package id.bni.nara.module.assistant.model.dto.response;

public record SpendingAnomalyItemDto(
        String categoryCode,
        String categoryName,
        String iconKey,
        String color,
        long currentAmount,
        long baselineAverage,
        long deltaAmount,
        double increasePercentage,
        String period
) {}
