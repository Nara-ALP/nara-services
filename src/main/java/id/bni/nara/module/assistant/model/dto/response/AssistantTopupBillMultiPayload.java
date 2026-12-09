package id.bni.nara.module.assistant.model.dto.response;

import java.util.List;

public record AssistantTopupBillMultiPayload(
        String kind,
        String categoryLabel,
        Long requestedAmount,
        List<AssistantTopupBillOptionDto> options
) implements AssistantPayload {}
