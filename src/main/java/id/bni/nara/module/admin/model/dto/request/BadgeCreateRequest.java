package id.bni.nara.module.admin.model.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

@Schema(description = "Admin request to create a badge definition")
public record BadgeCreateRequest(
        @Schema(example = "HEMAT_TRANSPORT") @NotBlank
        @Pattern(regexp = "^[A-Z][A-Z0-9_]{2,31}$", message = "Kode badge 3-32 karakter, diawali huruf besar.") String badgeCode,
        @Schema(example = "Komuter Hemat") @NotBlank @Size(max = 40) String title,
        @Schema(example = "Jaga ongkos transportasi tetap di bawah batas mingguan.") @Size(max = 160) String description,
        @Schema(example = "zap") @NotBlank
        @Pattern(regexp = "sparkles|trending|zap|utensils|shopping|users|ticket|award") String iconKey,
        @Schema(example = "SILVER") @NotBlank @Pattern(regexp = "BRONZE|SILVER|GOLD") String tier,
        @Schema(example = "HEMAT") @NotBlank @Pattern(regexp = "HEMAT|DISIPLIN|SOSIAL|GROWTH") String category,
        @Schema(example = "1") @NotNull @Min(1) @Max(1000) Integer defaultTarget,
        @Schema(example = "25") @Min(0) @Max(500) Integer xpBonus,
        @NotNull Boolean isActive
) {}
