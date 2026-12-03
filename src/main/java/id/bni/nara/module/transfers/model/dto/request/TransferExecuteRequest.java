package id.bni.nara.module.transfers.model.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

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
