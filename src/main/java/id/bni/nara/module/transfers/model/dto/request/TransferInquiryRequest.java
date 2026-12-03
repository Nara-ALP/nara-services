package id.bni.nara.module.transfers.model.dto.request;

import jakarta.validation.constraints.NotBlank;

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
