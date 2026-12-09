package id.bni.nara.module.transfers.model.dto.internal;

public record ResolvedTransferDestination(
        String recipientId,
        String bankCode,
        String accountNumber,
        String holderName,
        boolean proxyInternalMatch
) {
    public ResolvedTransferDestination(
            String recipientId,
            String bankCode,
            String accountNumber,
            String holderName
    ) {
        this(recipientId, bankCode, accountNumber, holderName, false);
    }
}
