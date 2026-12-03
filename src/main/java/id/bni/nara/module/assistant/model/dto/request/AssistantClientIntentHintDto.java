package id.bni.nara.module.assistant.model.dto.request;

public record AssistantClientIntentHintDto(
        String tier0Action,
        Long extractedAmount,
        String recipientHint,
        String confidence,
        String source
) {}
