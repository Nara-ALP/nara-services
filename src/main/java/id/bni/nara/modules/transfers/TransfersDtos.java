package id.bni.nara.modules.transfers;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import java.util.List;

public final class TransfersDtos {

    private TransfersDtos() {
    }

    public record BankItemDto(
            String bankCode,
            String bankName,
            String shortName,
            boolean supportsBiFast
    ) {
    }

    public record RecipientItemDto(
            String id,
            String aliasName,
            String accountHolderName,
            String initials,
            String bankCode,
            String bankName,
            String accountNumber,
            boolean isSaved,
            boolean isFavorite,
            String lastTransferredAt
    ) {
    }

    public record RecipientsListDataDto(
            int savedLimit,
            int savedCount,
            List<RecipientItemDto> items
    ) {
    }

    public record SaveRecipientRequest(
            @NotBlank(message = "Nama alias wajib diisi.")
            @Size(max = 25, message = "Nama alias maksimal 25 karakter.")
            String aliasName,
            @NotBlank(message = "Kode bank wajib diisi.")
            String bankCode,
            @NotBlank(message = "Nomor rekening wajib diisi.")
            @Size(min = 6, max = 32, message = "Nomor rekening harus 6-32 karakter.")
            String accountNumber
    ) {
    }

    public record SaveRecipientDataDto(
            String id,
            String aliasName,
            String bankCode,
            String bankName,
            String accountNumber,
            boolean isSaved
    ) {
    }

    public record TransferInquiryRequest(
            @NotBlank(message = "Tipe inquiry wajib diisi (ACCOUNT atau PROXY).")
            String type,
            String bankCode,
            String accountNumber,
            String proxyValue,
            @NotBlank(message = "Metode transfer wajib diisi.")
            String transferMethod
    ) {
    }

    public record InquiryRecipientDto(
            String accountHolderName,
            String bankCode,
            String bankName,
            String accountNumber,
            String initials
    ) {
    }

    public record TransferMethodOptionDto(
            String code,
            String label,
            long adminFee
    ) {
    }

    public record TransferPurposeOptionDto(
            String code,
            String label
    ) {
    }

    public record TransferInquiryDataDto(
            String inquiryToken,
            String expiresAt,
            InquiryRecipientDto recipient,
            List<TransferMethodOptionDto> availableMethods,
            List<TransferPurposeOptionDto> purposes
    ) {
    }

    public record TransferExecuteRequest(
            @NotBlank(message = "Token inquiry wajib diisi.")
            String inquiryToken,
            @NotBlank(message = "Rekening sumber wajib diisi.")
            String sourceAccountId,
            @Positive(message = "Nominal transfer harus lebih dari 0.")
            long amount,
            @NotBlank(message = "Metode transfer wajib diisi.")
            String transferMethod,
            String purposeCode,
            @Size(max = 50, message = "Catatan maksimal 50 karakter.")
            String note,
            @NotBlank(message = "PIN wajib diisi.")
            String pin
    ) {
    }

    public record ReceiptRecipientDto(
            String accountHolderName,
            String bankName,
            String accountNumber,
            boolean isSaved
    ) {
    }

    public record ReceiptSourceAccountDto(
            String productName,
            String maskedAccountNumber,
            long remainingBalance
    ) {
    }

    public record TransferReceiptDataDto(
            String refId,
            String status,
            String timestamp,
            String formattedTimestamp,
            long amount,
            long adminFee,
            long totalAmount,
            ReceiptRecipientDto recipient,
            ReceiptSourceAccountDto sourceAccount
    ) {
    }
}
