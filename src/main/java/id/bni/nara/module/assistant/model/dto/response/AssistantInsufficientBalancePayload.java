package id.bni.nara.module.assistant.model.dto.response;

import id.bni.nara.module.accounts.model.dto.response.AccountItemDto;

import java.util.List;

public record AssistantInsufficientBalancePayload(
        String kind,
        long requiredAmount,
        long availableBalance,
        AccountItemDto currentSource,
        List<AccountItemDto> alternativeSources,
        PendingTargetDto pendingTarget
) implements AssistantPayload {}
