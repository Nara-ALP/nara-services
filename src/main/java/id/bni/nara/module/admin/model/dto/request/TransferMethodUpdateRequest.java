package id.bni.nara.module.admin.model.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

@Schema(description = "Admin request to update fee & limits of a transfer method")
public record TransferMethodUpdateRequest(
        @Schema(example = "2500") @NotNull @Min(0) @Max(100_000) Long feeAmount,
        @Schema(example = "10000") @NotNull @Min(1) @Max(1_000_000_000) Long minAmount,
        @Schema(example = "250000000") @NotNull @Min(1) @Max(1_000_000_000) Long maxAmount,
        @NotNull Boolean isActive
) {}
