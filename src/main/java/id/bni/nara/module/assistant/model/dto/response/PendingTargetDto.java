package id.bni.nara.module.assistant.model.dto.response;

public record PendingTargetDto(
        String type,
        String bankCode,
        String accountNumber,
        long amount
) {}
