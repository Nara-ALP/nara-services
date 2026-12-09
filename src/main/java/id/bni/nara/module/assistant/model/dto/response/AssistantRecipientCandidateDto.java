package id.bni.nara.module.assistant.model.dto.response;

public record AssistantRecipientCandidateDto(
        String id,
        String aliasName,
        String accountHolderName,
        String bankCode,
        String bankName,
        String accountNumber,
        String last4Digits,
        String initials
) {}
