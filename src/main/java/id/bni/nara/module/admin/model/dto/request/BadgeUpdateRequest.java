package id.bni.nara.module.admin.model.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

@Schema(description = "Admin request to update a badge definition (badgeCode is immutable)")
public record BadgeUpdateRequest(
        @NotBlank @Size(max = 40) String title,
        @Size(max = 160) String description,
        @NotBlank @Pattern(regexp = "sparkles|trending|zap|utensils|shopping|users|ticket|award") String iconKey,
        @NotBlank @Pattern(regexp = "BRONZE|SILVER|GOLD") String tier,
        @NotBlank @Pattern(regexp = "HEMAT|DISIPLIN|SOSIAL|GROWTH") String category,
        @NotNull @Min(1) @Max(1000) Integer defaultTarget,
        @Min(0) @Max(500) Integer xpBonus,
        @NotNull Boolean isActive
) {}
