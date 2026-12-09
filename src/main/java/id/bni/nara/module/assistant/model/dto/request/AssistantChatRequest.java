package id.bni.nara.module.assistant.model.dto.request;

import jakarta.validation.constraints.NotBlank;

public record AssistantChatRequest(
        @NotBlank(message = "Session ID is required.") String sessionId,
        @NotBlank(message = "Message cannot be blank.") String message,
        String preferredSourceAccountId,
        String selectedOptionId,
        AssistantClientIntentHintDto intentHint
) {}
