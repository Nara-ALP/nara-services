package id.bni.nara.module.auth.service;

import id.bni.nara.common.config.SecurityProperties;
import id.bni.nara.common.constants.ErrorCodeEnum;
import id.bni.nara.common.exception.error.BusinessException;
import id.bni.nara.common.security.AuthPrincipal;
import id.bni.nara.common.security.JwtService;
import id.bni.nara.common.util.AccountMaskingUtil;
import id.bni.nara.common.util.CryptoHashUtil;
import id.bni.nara.common.util.WibTimeUtil;
import id.bni.nara.module.auth.model.dto.request.BiometricEnrollRequest;
import id.bni.nara.module.auth.model.dto.request.BiometricLoginRequest;
import id.bni.nara.module.auth.model.dto.request.LoginRequest;
import id.bni.nara.module.auth.model.dto.request.RefreshTokenRequest;
import id.bni.nara.module.auth.model.dto.response.AuthSessionData;
import id.bni.nara.module.auth.model.dto.response.RefreshTokenData;
import id.bni.nara.module.auth.model.dto.response.UserProfileDto;
import id.bni.nara.module.auth.model.entity.AppUser;
import id.bni.nara.module.auth.model.entity.AuthSession;
import id.bni.nara.module.auth.model.entity.UserCredential;
import id.bni.nara.module.auth.repository.AppUserRepository;
import id.bni.nara.module.auth.repository.AuthSessionRepository;
import id.bni.nara.module.auth.repository.UserCredentialRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;

@Service
public class AuthService {

    private final AppUserRepository userRepository;
    private final UserCredentialRepository credentialRepository;
    private final AuthSessionRepository sessionRepository;
    private final PinVerificationService pinVerificationService;
    private final SecurityEventService securityEventService;
    private final JwtService jwtService;
    private final SecurityProperties securityProperties;

    public AuthService(
            AppUserRepository userRepository,
            UserCredentialRepository credentialRepository,
            AuthSessionRepository sessionRepository,
            PinVerificationService pinVerificationService,
            SecurityEventService securityEventService,
            JwtService jwtService,
            SecurityProperties securityProperties
    ) {
        this.userRepository = userRepository;
        this.credentialRepository = credentialRepository;
        this.sessionRepository = sessionRepository;
        this.pinVerificationService = pinVerificationService;
        this.securityEventService = securityEventService;
        this.jwtService = jwtService;
        this.securityProperties = securityProperties;
    }

    @Transactional
    public AuthSessionData login(LoginRequest request, String ipAddress) {
        AppUser user = userRepository.findByEmailOrIdentifierIgnoreCase(request.identifier().trim())
                .orElseThrow(() -> new BusinessException(ErrorCodeEnum.UNAUTHORIZED, "Identifier atau PIN tidak valid."));

        if (!"ACTIVE".equals(user.getStatus())) {
            throw new BusinessException(ErrorCodeEnum.FORBIDDEN, "Akun sedang tidak aktif atau terkunci. Hubungi layanan BNI.");
        }

        pinVerificationService.verifyPinOrThrow(user.getId(), request.pin(), null, null, ipAddress, true);
        return createSessionResponse(user, request.deviceId());
    }

    @Transactional
    public AuthSessionData biometricLogin(BiometricLoginRequest request, String ipAddress) {
        String token = request.biometricToken().trim();
        if ("true".equalsIgnoreCase(token) || "false".equalsIgnoreCase(token) || token.length() < 12) {
            throw new BusinessException(ErrorCodeEnum.UNAUTHORIZED, "Token biometrik tidak valid.");
        }

        String candidateHash = CryptoHashUtil.sha256Hex(request.deviceId().trim() + ":" + token);
        UserCredential matched = credentialRepository.findAll().stream()
                .filter(c -> candidateHash.equals(c.getBiometricTokenHash()))
                .findFirst()
                .orElseThrow(() -> new BusinessException(ErrorCodeEnum.UNAUTHORIZED,
                        "Perangkat belum terdaftar untuk login biometrik. Silakan login dengan PIN."));

        AppUser user = userRepository.findById(matched.getUserId())
                .orElseThrow(() -> new BusinessException(ErrorCodeEnum.UNAUTHORIZED, "Pengguna tidak ditemukan."));

        if (!"ACTIVE".equals(user.getStatus())) {
            throw new BusinessException(ErrorCodeEnum.FORBIDDEN, "Akun sedang tidak aktif atau terkunci.");
        }

        securityEventService.log(user.getId(), null, null, "LOGIN_BIOMETRIC", ipAddress,
                "{\"deviceId\":\"" + request.deviceId().trim() + "\"}");
        return createSessionResponse(user, request.deviceId());
    }

    @Transactional
    public void enrollBiometric(String userId, BiometricEnrollRequest request, String ipAddress) {
        UserCredential cred = credentialRepository.findByUserIdForUpdate(userId)
                .orElseThrow(() -> new BusinessException(ErrorCodeEnum.UNAUTHORIZED, "Kredensial tidak ditemukan."));
        String hash = CryptoHashUtil.sha256Hex(request.deviceId().trim() + ":" + request.biometricToken().trim());
        cred.setBiometricTokenHash(hash);
        cred.setUpdatedAt(WibTimeUtil.nowWib());
        credentialRepository.save(cred);
        securityEventService.log(userId, null, null, "BIOMETRIC_ENROLLED", ipAddress,
                "{\"deviceId\":\"" + request.deviceId().trim() + "\"}");
    }

    @Transactional
    public RefreshTokenData refresh(RefreshTokenRequest request, String ipAddress) {
        String rawRefresh = request.refreshToken().trim();
        String hash = CryptoHashUtil.sha256Hex(rawRefresh);
        AuthSession existing = sessionRepository.findByRefreshTokenHash(hash)
                .orElseThrow(() -> new BusinessException(ErrorCodeEnum.UNAUTHORIZED, "Refresh token tidak valid."));

        OffsetDateTime now = WibTimeUtil.nowWib();
        if (existing.getRevokedAt() != null) {
            // Token replay detected: revoke all active sessions for user
            sessionRepository.revokeAllActiveByUserId(existing.getUserId(), now);
            securityEventService.log(existing.getUserId(), existing.getId(), null, "REFRESH_REPLAY_DETECTED", ipAddress, "{}");
            throw new BusinessException(ErrorCodeEnum.UNAUTHORIZED, "Sesi tidak valid. Silakan login ulang.");
        }
        if (existing.getExpiresAt().isBefore(now)) {
            throw new BusinessException(ErrorCodeEnum.TOKEN_EXPIRED, "Refresh token sudah kedaluwarsa. Silakan login ulang.");
        }

        AppUser user = userRepository.findById(existing.getUserId())
                .orElseThrow(() -> new BusinessException(ErrorCodeEnum.UNAUTHORIZED, "Pengguna tidak ditemukan."));

        // Rotate: revoke old session and issue fresh pair
        existing.setRevokedAt(now);
        sessionRepository.save(existing);

        String newSessionId = "ses_" + CryptoHashUtil.newUuid().substring(0, 32);
        String newRefreshToken = CryptoHashUtil.randomTokenHex(32);
        long refreshDays = securityProperties.refreshExpDays() > 0 ? securityProperties.refreshExpDays() : 7L;
        AuthSession nextSession = new AuthSession(
                newSessionId,
                user.getId(),
                existing.getDeviceId(),
                CryptoHashUtil.sha256Hex(newRefreshToken),
                now,
                now.plusDays(refreshDays)
        );
        sessionRepository.save(nextSession);

        String newAccessToken = jwtService.issueAccessToken(
                user.getId(),
                user.getEmailOrIdentifier(),
                user.getRole(),
                newSessionId
        );
        return new RefreshTokenData(newAccessToken, newRefreshToken);
    }

    @Transactional
    public void logout(AuthPrincipal principal, String ipAddress) {
        if (principal == null) {
            return;
        }
        OffsetDateTime now = WibTimeUtil.nowWib();
        if (principal.sessionId() != null) {
            sessionRepository.findById(principal.sessionId()).ifPresent(session -> {
                if (session.getUserId().equals(principal.userId()) && session.getRevokedAt() == null) {
                    session.setRevokedAt(now);
                    sessionRepository.save(session);
                }
            });
        }
        securityEventService.log(principal.userId(), principal.sessionId(), null, "LOGOUT", ipAddress, "{}");
    }

    private AuthSessionData createSessionResponse(AppUser user, String deviceId) {
        OffsetDateTime now = WibTimeUtil.nowWib();
        long refreshDays = securityProperties.refreshExpDays() > 0 ? securityProperties.refreshExpDays() : 7L;

        String sessionId = "ses_" + CryptoHashUtil.newUuid().substring(0, 32);
        String refreshToken = CryptoHashUtil.randomTokenHex(32);
        AuthSession session = new AuthSession(
                sessionId,
                user.getId(),
                deviceId.trim(),
                CryptoHashUtil.sha256Hex(refreshToken),
                now,
                now.plusDays(refreshDays)
        );
        sessionRepository.save(session);

        String accessToken = jwtService.issueAccessToken(
                user.getId(),
                user.getEmailOrIdentifier(),
                user.getRole(),
                sessionId
        );

        String displayName = user.getDisplayName() != null ? user.getDisplayName() : user.getFullName();
        UserProfileDto profile = new UserProfileDto(
                user.getId(),
                user.getFullName(),
                displayName,
                AccountMaskingUtil.extractInitials(user.getFullName()),
                user.getPoinWondr(),
                user.getRole()
        );
        return new AuthSessionData(accessToken, refreshToken, jwtService.getAccessExpSeconds(), profile);
    }
}
