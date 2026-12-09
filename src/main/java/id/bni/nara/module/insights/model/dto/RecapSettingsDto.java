package id.bni.nara.module.insights.model.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

public record RecapSettingsDto(
        @Min(value = 1, message = "Cycle start day must be at least 1.")
        @Max(value = 28, message = "Cycle start day must be at most 28.")
        int startDayOfMonth,
        boolean weeklyHighlightEnabled,
        boolean monthlyHighlightEnabled
) {
}
