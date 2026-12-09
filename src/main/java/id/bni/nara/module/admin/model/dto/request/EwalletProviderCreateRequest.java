package id.bni.nara.module.admin.model.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

@Schema(description = "Admin request to register a new e-wallet provider")
public record EwalletProviderCreateRequest(
        @Schema(example = "ISAKU") @NotBlank
        @Pattern(regexp = "^[A-Z0-9_]{2,20}$", message = "Kode provider 2-20 karakter huruf besar, angka, atau underscore.") String providerCode,
        @Schema(example = "i.saku") @NotBlank @Size(max = 40) String providerName,
        @Schema(example = "1000") @NotNull @Min(0) @Max(100_000) Long adminFee,
        @Schema(example = "10000") @NotNull @Min(1) @Max(1_000_000_000) Long minTopupAmount,
        @Schema(example = "10000000") @NotNull @Min(1) @Max(1_000_000_000) Long maxTopupAmount,
        @Schema(description = "Alias untuk NLU, dipisah koma", example = "isaku,i saku") @NotBlank @Size(max = 400) String aliasesCsv,
        @Schema(example = "#E31E24") @NotBlank
        @Pattern(regexp = "^#[0-9A-Fa-f]{6}$", message = "Warna harus format #RRGGBB.") String brandColor,
        @NotNull Boolean isActive
) {}
