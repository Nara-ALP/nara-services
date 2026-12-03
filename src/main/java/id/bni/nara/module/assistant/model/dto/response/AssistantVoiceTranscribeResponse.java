package id.bni.nara.module.assistant.model.dto.response;

public record AssistantVoiceTranscribeResponse(
        String transcript,
        Integer durationSec
) {}
