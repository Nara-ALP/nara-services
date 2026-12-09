package id.bni.nara.module.admin.model.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

@Schema(description = "Admin request to update user account status and/or unlock PIN")
public record UpdateUserStatusRequest(
        @Schema(description = "Target user status", allowableValues = {"ACTIVE", "LOCKED", "CLOSED"}, example = "ACTIVE")
        @NotBlank(message = "Status is required.")
        @Pattern(regexp = "ACTIVE|LOCKED|CLOSED", message = "Status must be ACTIVE, LOCKED, or CLOSED.")
        String status,
        @Schema(description = "Reset failed PIN attempts and clear PIN lockout timer", example = "true")
        boolean unlockPin
) {}
