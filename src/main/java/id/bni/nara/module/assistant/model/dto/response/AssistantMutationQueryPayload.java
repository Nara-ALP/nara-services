package id.bni.nara.module.assistant.model.dto.response;

import id.bni.nara.module.insights.model.dto.response.CategoryTransactionItemDto;

import java.util.List;

public record AssistantMutationQueryPayload(
        String kind,
        String period,
        String periodLabel,
        String categoryCode,
        String categoryLabel,
        long totalAmount,
        int transactionCount,
        List<CategoryTransactionItemDto> topTransactions
) implements AssistantPayload {}
