package id.bni.nara.module.insights.model.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

public record RecapSettingsDto(
        @Min(value = 1, message = "Tanggal mulai siklus minimal 1.")
        @Max(value = 28, message = "Tanggal mulai siklus maksimal 28.")
        int startDayOfMonth,
        boolean weeklyHighlightEnabled,
        boolean monthlyHighlightEnabled
) {
}
