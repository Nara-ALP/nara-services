package id.bni.nara.module.auth.model.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

@Schema(description = "PIN-based login payload")
public record LoginRequest(
        @Schema(description = "Registered user email", example = "nara.demo@example.com")
        @NotBlank(message = "Email is required.")
        @Email(message = "Email format is invalid.") String email,
        @Schema(description = "6-digit numeric PIN", example = "123456")
        @NotBlank(message = "PIN is required.")
        @Pattern(regexp = "\\d{6}", message = "PIN must be 6 digits.") String pin,
        @Schema(description = "Client device identifier", example = "wondr-rn-device-001")
        @NotBlank(message = "Device ID is required.") String deviceId
) {
}
