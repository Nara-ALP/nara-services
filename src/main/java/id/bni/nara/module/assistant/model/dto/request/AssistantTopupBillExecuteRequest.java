package id.bni.nara.module.assistant.model.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;

public record AssistantTopupBillExecuteRequest(
        @NotBlank(message = "Intent ID is required.") String intentId,
        @NotBlank(message = "Inquiry token is required.") String inquiryToken,
        @NotBlank(message = "Option ID is required.") String optionId,
        @NotBlank(message = "Source account ID is required.") String sourceAccountId,
        @Positive(message = "Top-up amount must be greater than 0.") long amount,
        @NotBlank(message = "PIN is required.") String pin
) {}
