package id.bni.nara.common.security;

public record AuthPrincipal(
        String userId,
        String email,
        String role,
        String sessionId
) {
}
