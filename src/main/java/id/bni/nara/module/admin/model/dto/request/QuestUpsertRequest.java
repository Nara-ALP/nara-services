package id.bni.nara.module.admin.model.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * Body for POST /admin/quests (code required) and PUT /admin/quests/{id} (code ignored — immutable).
 */
@Schema(description = "Admin request to create or update a quest template")
public record QuestUpsertRequest(
        @Schema(description = "Wajib saat create, diabaikan saat update", example = "QST_HEMAT_KOPI")
        @Pattern(regexp = "^QST_[A-Z0-9_]{2,40}$", message = "Kode quest harus diawali QST_ diikuti 2-40 huruf besar/angka/underscore.") String code,
        @Schema(example = "Jaga jajan kopi minggu ini di bawah Rp100rb") @NotBlank @Size(max = 60) String title,
        @Schema(example = "Kurangi frekuensi beli kopi untuk menabung lebih banyak.") @Size(max = 300) String description,
        @Schema(example = "SPEND_CAP") @NotBlank @Pattern(regexp = "SPEND_CAP|ACTION_COUNT", message = "Tipe quest hanya SPEND_CAP atau ACTION_COUNT.") String questType,
        @Schema(example = "FOOD_BEVERAGE") @NotBlank
        @Pattern(regexp = "FOOD_BEVERAGE|TRANSPORT|SHOPPING|TOPUP|OUTGOING_TRANSFER|ALL_HEALTHY|ALL") String categoryCode,
        @Schema(description = "Wajib untuk SPEND_CAP (Rp1.000–Rp100.000.000)", example = "100000", nullable = true) Long targetLimit,
        @Schema(description = "Wajib untuk ACTION_COUNT (1–100)", example = "null", nullable = true) Integer targetCount,
        @Schema(example = "bdg_food", nullable = true) String rewardBadgeCode,
        @Schema(example = "Voucher Kopi Rp10.000") @NotBlank @Size(max = 60) String rewardVoucherTitle,
        @Schema(example = "Merchant QRIS Kopi", nullable = true) @Size(max = 60) String rewardMerchantScope,
        @Schema(example = "10000") @NotNull @Min(1) @Max(1_000_000) Long rewardDiscountAmount,
        @Schema(example = "7") @NotNull @Min(1) @Max(365) Integer durationDays,
        @NotNull Boolean isActive
) {}
