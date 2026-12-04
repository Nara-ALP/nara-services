package id.bni.nara.module.auth.model.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

public record LoginRequest(
        @NotBlank(message = "Identifier is required.") String identifier,
        @NotBlank(message = "PIN is required.")
        @Pattern(regexp = "\\d{6}", message = "PIN must be 6 digits.") String pin,
        @NotBlank(message = "Device ID is required.") String deviceId
) {
}
