package id.bni.nara.module.transfers.model.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;

@Schema(description = "Transfer inquiry request by account number or BI-Fast proxy")
public record TransferInquiryRequest(
        @Schema(description = "Inquiry mode", allowableValues = {"ACCOUNT", "PROXY"}, example = "ACCOUNT")
        @NotBlank(message = "Tipe inquiry wajib diisi (ACCOUNT atau PROXY).")
        String type,
        @Schema(description = "Destination bank code (required when type = ACCOUNT)", example = "009")
        String bankCode,
        @Schema(description = "Destination account number (required when type = ACCOUNT)", example = "2000000001")
        String accountNumber,
        @Schema(description = "BI-Fast proxy email/alias/account (required when type = PROXY)", example = "nara.demo@example.com")
        String proxyValue,
        @Schema(description = "Transfer method code", allowableValues = {"INTERNAL", "BI_FAST", "REALTIME_ONLINE"}, example = "BI_FAST")
        @NotBlank(message = "Metode transfer wajib diisi.")
        String transferMethod
) {
}
