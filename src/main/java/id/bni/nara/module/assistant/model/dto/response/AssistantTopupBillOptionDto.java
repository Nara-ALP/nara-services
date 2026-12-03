package id.bni.nara.module.assistant.model.dto.response;

public record AssistantTopupBillOptionDto(
        String id,
        String category,
        String providerCode,
        String providerName,
        String customerId,
        String customerLabel,
        Long billAmount,
        long adminFee
) {}
