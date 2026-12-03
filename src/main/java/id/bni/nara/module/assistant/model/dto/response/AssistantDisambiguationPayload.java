package id.bni.nara.module.assistant.model.dto.response;

import java.util.List;

public record AssistantDisambiguationPayload(
        String kind,
        String queryName,
        Long amount,
        List<AssistantRecipientCandidateDto> candidates
) implements AssistantPayload {}
