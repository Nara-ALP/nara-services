package id.bni.nara.module.auth.model.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

public record LoginRequest(
        @NotBlank(message = "Identifier wajib diisi.") String identifier,
        @NotBlank(message = "PIN wajib diisi.")
        @Pattern(regexp = "\\d{6}", message = "PIN harus 6 digit angka.") String pin,
        @NotBlank(message = "Device ID wajib diisi.") String deviceId
) {
}
