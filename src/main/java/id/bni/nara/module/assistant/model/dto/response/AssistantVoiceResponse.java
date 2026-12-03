package id.bni.nara.module.assistant.model.dto.response;

public record AssistantVoiceResponse(
        String transcript,
        AssistantChatResponse assistant
) {}
