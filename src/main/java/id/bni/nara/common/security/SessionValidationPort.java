package id.bni.nara.common.security;

/**
 * Port in the shared security kernel so {@link JwtAuthenticationFilter} validates active sessions
 * and user status without depending directly on {@code module.auth} internals (DIP).
 */
public interface SessionValidationPort {

    void validateActiveSessionAndUser(AuthPrincipal principal);
}
