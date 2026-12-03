package id.bni.nara.module.auth.model.dto.request;

import jakarta.validation.constraints.NotBlank;

public record BiometricEnrollRequest(
        @NotBlank(message = "Device ID wajib diisi.") String deviceId,
        @NotBlank(message = "Biometric token wajib diisi.") String biometricToken
) {
}
