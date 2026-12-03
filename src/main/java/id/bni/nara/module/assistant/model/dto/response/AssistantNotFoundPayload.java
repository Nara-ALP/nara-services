package id.bni.nara.module.assistant.model.dto.response;

public record AssistantNotFoundPayload(
        String kind,
        String queryName
) implements AssistantPayload {}
