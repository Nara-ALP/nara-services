package id.bni.nara.module.insights.model.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

public record InsightFeedbackRequest(
        @NotBlank(message = "Feedback is required.")
        @Pattern(regexp = "LIKE|DISLIKE", message = "Feedback must be LIKE or DISLIKE.")
        String feedback
) {
}
