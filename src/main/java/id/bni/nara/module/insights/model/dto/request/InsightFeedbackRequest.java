package id.bni.nara.module.insights.model.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

public record InsightFeedbackRequest(
        @NotBlank(message = "Feedback wajib diisi.")
        @Pattern(regexp = "LIKE|DISLIKE", message = "Feedback harus LIKE atau DISLIKE.")
        String feedback
) {
}
