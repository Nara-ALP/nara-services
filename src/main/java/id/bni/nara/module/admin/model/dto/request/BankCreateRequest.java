package id.bni.nara.module.admin.model.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

@Schema(description = "Admin request to register a new destination bank")
public record BankCreateRequest(
        @Schema(example = "451") @NotBlank @Pattern(regexp = "^\\d{3}$", message = "Kode bank harus 3 digit angka.") String bankCode,
        @Schema(example = "BANK SYARIAH INDONESIA") @NotBlank @Size(max = 100) String bankName,
        @Schema(example = "BSI") @NotBlank @Size(max = 40) String shortName,
        @Schema(example = "BSMDIDJA", nullable = true)
        @Pattern(regexp = "^[A-Z0-9]{8}([A-Z0-9]{3})?$", message = "BIC harus 8 atau 11 karakter huruf besar/angka.") String bicCode,
        @NotNull Boolean supportsBiFast,
        @NotNull Boolean supportsOnline,
        @NotNull Boolean isActive
) {}
