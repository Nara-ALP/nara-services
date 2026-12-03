package id.bni.nara.common.security;

import id.bni.nara.common.config.SecurityProperties;
import id.bni.nara.common.constants.ErrorCodeEnum;
import id.bni.nara.common.exception.error.BusinessException;
import id.bni.nara.common.util.CryptoHashUtil;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.ExpiredJwtException;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;
import javax.crypto.SecretKey;

@Service
public class JwtService {

    private final SecretKey signingKey;
    private final long accessExpSeconds;

    public JwtService(SecurityProperties props) {
        byte[] secretBytes = props.jwtSecret().getBytes(StandardCharsets.UTF_8);
        if (secretBytes.length < 32) {
            secretBytes = CryptoHashUtil.sha256Hex(props.jwtSecret()).getBytes(StandardCharsets.UTF_8);
        }
        this.signingKey = Keys.hmacShaKeyFor(secretBytes);
        this.accessExpSeconds = props.accessExpSeconds() > 0 ? props.accessExpSeconds() : 900L;
    }

    public String issueAccessToken(String userId, String email, String role, String sessionId) {
        Instant now = Instant.now();
        Instant exp = now.plusSeconds(accessExpSeconds);
        return Jwts.builder()
                .subject(userId)
                .claim("email", email)
                .claim("role", role)
                .claim("sid", sessionId)
                .issuedAt(Date.from(now))
                .expiration(Date.from(exp))
                .signWith(signingKey)
                .compact();
    }

    public AuthPrincipal parseAccessToken(String token) {
        try {
            Claims claims = Jwts.parser()
                    .verifyWith(signingKey)
                    .build()
                    .parseSignedClaims(token)
                    .getPayload();

            String userId = claims.getSubject();
            String email = claims.get("email", String.class);
            String role = claims.get("role", String.class);
            String sessionId = claims.get("sid", String.class);
            if (userId == null || role == null) {
                throw new BusinessException(ErrorCodeEnum.UNAUTHORIZED, "Token tidak valid.");
            }
            return new AuthPrincipal(userId, email, role, sessionId);
        } catch (ExpiredJwtException ex) {
            throw new BusinessException(ErrorCodeEnum.TOKEN_EXPIRED, "Sesi login telah berakhir. Memperbarui token...");
        } catch (JwtException | IllegalArgumentException ex) {
            throw new BusinessException(ErrorCodeEnum.UNAUTHORIZED, "Token otorisasi tidak valid.");
        }
    }

    public long getAccessExpSeconds() {
        return accessExpSeconds;
    }
}
