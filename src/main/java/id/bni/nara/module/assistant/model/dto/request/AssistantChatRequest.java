package id.bni.nara.module.assistant.model.dto.request;

import jakarta.validation.constraints.NotBlank;

public record AssistantChatRequest(
        @NotBlank(message = "sessionId wajib diisi.") String sessionId,
        @NotBlank(message = "Pesan tidak boleh kosong.") String message,
        String preferredSourceAccountId,
        String selectedOptionId,
        AssistantClientIntentHintDto intentHint
) {}
