package id.bni.nara.module.admin.model.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

@Schema(description = "Admin request to update a bank (bankCode is immutable)")
public record BankUpdateRequest(
        @NotBlank @Size(max = 100) String bankName,
        @NotBlank @Size(max = 40) String shortName,
        @Pattern(regexp = "^[A-Z0-9]{8}([A-Z0-9]{3})?$", message = "BIC harus 8 atau 11 karakter huruf besar/angka.") String bicCode,
        @NotNull Boolean supportsBiFast,
        @NotNull Boolean supportsOnline,
        @NotNull Boolean isActive
) {}
