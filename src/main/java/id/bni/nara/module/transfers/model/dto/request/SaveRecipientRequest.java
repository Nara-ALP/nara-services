package id.bni.nara.module.transfers.model.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record SaveRecipientRequest(
        @NotBlank(message = "Alias name is required.")
        @Size(max = 25, message = "Alias name must be at most 25 characters.")
        String aliasName,
        @NotBlank(message = "Bank code is required.")
        String bankCode,
        @NotBlank(message = "Account number is required.")
        @Size(min = 6, max = 32, message = "Account number must be between 6 and 32 characters.")
        String accountNumber
) {
}
