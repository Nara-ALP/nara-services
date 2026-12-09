package id.bni.nara.module.assistant.model.dto.response;

import id.bni.nara.module.accounts.model.dto.response.AccountItemDto;

public record AssistantTopupBillPayload(
        String kind,
        AssistantTopupBillOptionDto option,
        long amount,
        AccountItemDto sourceAccount,
        String inquiryToken
) implements AssistantPayload {}
