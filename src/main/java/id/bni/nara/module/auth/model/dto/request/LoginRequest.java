package id.bni.nara.module.auth.model.dto.request;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

public record LoginRequest(
        @NotBlank(message = "Email is required.")
        @Email(message = "Email format is invalid.") String email,
        @NotBlank(message = "PIN is required.")
        @Pattern(regexp = "\\d{6}", message = "PIN must be 6 digits.") String pin,
        @NotBlank(message = "Device ID is required.") String deviceId
) {
}
