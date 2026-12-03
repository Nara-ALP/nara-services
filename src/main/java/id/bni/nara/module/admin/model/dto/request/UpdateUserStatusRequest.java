package id.bni.nara.module.admin.model.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

public record UpdateUserStatusRequest(
        @NotBlank @Pattern(regexp = "ACTIVE|LOCKED|CLOSED") String status,
        boolean unlockPin
) {}
