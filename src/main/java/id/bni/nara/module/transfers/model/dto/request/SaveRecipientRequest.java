package id.bni.nara.module.transfers.model.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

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
