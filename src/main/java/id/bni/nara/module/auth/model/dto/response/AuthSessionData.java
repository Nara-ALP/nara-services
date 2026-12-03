package id.bni.nara.module.auth.model.dto.response;

public record AuthSessionData(
        String accessToken,
        String refreshToken,
        long expiresIn,
        UserProfileDto user
) {
}
