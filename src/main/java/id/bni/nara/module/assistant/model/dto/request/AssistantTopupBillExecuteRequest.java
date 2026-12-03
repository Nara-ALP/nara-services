package id.bni.nara.module.assistant.model.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;

public record AssistantTopupBillExecuteRequest(
        @NotBlank(message = "intentId wajib diisi.") String intentId,
        @NotBlank(message = "inquiryToken wajib diisi.") String inquiryToken,
        @NotBlank(message = "optionId wajib diisi.") String optionId,
        @NotBlank(message = "Rekening sumber wajib diisi.") String sourceAccountId,
        @Positive(message = "Nominal top-up harus lebih dari 0.") long amount,
        @NotBlank(message = "PIN wajib diisi.") String pin
) {}
