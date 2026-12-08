package id.bni.nara.module.admin.model.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * Original contract: {@code {status, unlockPin}}. The Web Admin aliases {@code accountStatus},
 * {@code resetPinLockout} and {@code reason} are accepted as well; at least one change must be requested.
 */
@Schema(description = "Admin request to update user account status and/or unlock PIN")
public record UpdateUserStatusRequest(
        @Schema(description = "Target user status (original field)", allowableValues = {"ACTIVE", "LOCKED", "CLOSED"}, example = "ACTIVE")
        @Pattern(regexp = "ACTIVE|LOCKED|CLOSED") String status,
        @Schema(description = "Reset failed PIN attempts and clear PIN lockout timer (original field)", example = "true")
        Boolean unlockPin,
        @Schema(description = "Alias of status used by the Web Admin", allowableValues = {"ACTIVE", "LOCKED", "CLOSED"}, nullable = true)
        @Pattern(regexp = "ACTIVE|LOCKED|CLOSED") String accountStatus,
        @Schema(description = "Alias of unlockPin used by the Web Admin", nullable = true)
        Boolean resetPinLockout,
        @Schema(description = "Alasan perubahan, dicatat di audit trail", example = "Nasabah verifikasi via call center", nullable = true)
        @Size(min = 5, max = 200) String reason
) {
    public String effectiveStatus() {
        return accountStatus != null ? accountStatus : status;
    }

    public boolean effectiveUnlockPin() {
        return Boolean.TRUE.equals(unlockPin) || Boolean.TRUE.equals(resetPinLockout);
    }
}
