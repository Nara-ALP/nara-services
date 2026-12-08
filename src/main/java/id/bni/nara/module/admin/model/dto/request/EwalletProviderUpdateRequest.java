package id.bni.nara.module.admin.model.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

@Schema(description = "Admin request to update an e-wallet provider (providerCode is immutable)")
public record EwalletProviderUpdateRequest(
        @NotBlank @Size(max = 40) String providerName,
        @NotNull @Min(0) @Max(100_000) Long adminFee,
        @NotNull @Min(1) @Max(1_000_000_000) Long minTopupAmount,
        @NotNull @Min(1) @Max(1_000_000_000) Long maxTopupAmount,
        @NotBlank @Size(max = 400) String aliasesCsv,
        @NotBlank @Pattern(regexp = "^#[0-9A-Fa-f]{6}$", message = "Warna harus format #RRGGBB.") String brandColor,
        @NotNull Boolean isActive
) {}
