package id.bni.nara.module.assistant.model.dto.response;

public record AssistantChatResponse(
        String intentId,
        String intentType,
        String replyText,
        AssistantPayload payload
) {}
