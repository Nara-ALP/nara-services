package id.bni.nara.module.auth.model.dto.request;

import jakarta.validation.constraints.NotBlank;

public record BiometricLoginRequest(
        @NotBlank(message = "Device ID is required.") String deviceId,
        @NotBlank(message = "Biometric token is required.") String biometricToken
) {
}
