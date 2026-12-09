package id.bni.nara.module.transfers.model.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

@Schema(description = "Atomic transfer execution payload (requires single-use inquiryToken and 6-digit PIN)")
public record TransferExecuteRequest(
        @Schema(description = "Single-use 5-minute inquiry token from /transfers/inquiry", example = "inq_8f7e6d5c4b3a...")
        @NotBlank(message = "Inquiry token is required.")
        String inquiryToken,

        @Schema(description = "Source account ID owned by authenticated user", example = "acc_01")
        @NotBlank(message = "Source account ID is required.")
        String sourceAccountId,

        @Schema(description = "Transfer amount in IDR (positive decimal/integer)", example = "100000")
        @NotNull(message = "Transfer amount is required.")
        @Positive(message = "Transfer amount must be greater than 0.")
        BigDecimal amount,

        @Schema(description = "Transfer method code", allowableValues = {"INTERNAL", "BI_FAST", "REALTIME_ONLINE"}, example = "BI_FAST")
        @NotBlank(message = "Transfer method is required.")
        String transferMethod,

        @Schema(description = "Purpose code (e.g. OTHERS, FAMILY_SUPPORT, PURCHASE)", example = "OTHERS")
        String purposeCode,

        @Schema(description = "Optional transfer note (max 50 chars)", example = "Uang makan")
        @Size(max = 50, message = "Note must be at most 50 characters.")
        String note,

        @Schema(description = "6-digit user PIN for HITL verification", example = "123456")
        @NotBlank(message = "PIN is required.")
        String pin
) {
}
