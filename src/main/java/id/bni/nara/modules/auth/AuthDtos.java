package id.bni.nara.modules.auth;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

public final class AuthDtos {

    private AuthDtos() {
    }

    public record LoginRequest(
            @NotBlank(message = "Identifier wajib diisi.") String identifier,
            @NotBlank(message = "PIN wajib diisi.")
            @Pattern(regexp = "\\d{6}", message = "PIN harus 6 digit angka.") String pin,
            @NotBlank(message = "Device ID wajib diisi.") String deviceId
    ) {
    }

    public record BiometricLoginRequest(
            @NotBlank(message = "Device ID wajib diisi.") String deviceId,
            @NotBlank(message = "Biometric token wajib diisi.") String biometricToken
    ) {
    }

    public record BiometricEnrollRequest(
            @NotBlank(message = "Device ID wajib diisi.") String deviceId,
            @NotBlank(message = "Biometric token wajib diisi.") String biometricToken
    ) {
    }

    public record RefreshTokenRequest(
            @NotBlank(message = "Refresh token wajib diisi.") String refreshToken
    ) {
    }

    public record UserProfileDto(
            String id,
            String fullName,
            String displayName,
            String initials,
            int poin,
            String role
    ) {
    }

    public record AuthSessionData(
            String accessToken,
            String refreshToken,
            long expiresIn,
            UserProfileDto user
    ) {
    }

    public record RefreshTokenData(
            String accessToken,
            String refreshToken
    ) {
    }
}
