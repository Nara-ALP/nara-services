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
        @Pattern(regexp = "ACTIVE|LOCKED|CLOSED", message = "Status must be ACTIVE, LOCKED, or CLOSED.")
        String status,

        @Schema(description = "Reset failed PIN attempts and clear PIN lockout timer (original field)", example = "true")
        Boolean unlockPin,

        @Schema(description = "Alias of status used by the Web Admin", allowableValues = {"ACTIVE", "LOCKED", "CLOSED"}, nullable = true)
        @Pattern(regexp = "ACTIVE|LOCKED|CLOSED", message = "Account status must be ACTIVE, LOCKED, or CLOSED.")
        String accountStatus,

        @Schema(description = "Alias of unlockPin used by the Web Admin", nullable = true)
        Boolean resetPinLockout,

        @Schema(description = "Reason for change, recorded in audit trail", example = "Customer verified via call center", nullable = true)
        @Size(min = 5, max = 200, message = "Reason must be between 5 and 200 characters.")
        String reason
) {
    public String effectiveStatus() {
        return accountStatus != null ? accountStatus : status;
    }

    public boolean effectiveUnlockPin() {
        return Boolean.TRUE.equals(unlockPin) || Boolean.TRUE.equals(resetPinLockout);
    }
}
