package id.bni.nara.module.auth.model.dto.response;

public record RefreshTokenData(
        String accessToken,
        String refreshToken
) {
}
