package id.bni.nara.module.auth.service;

import id.bni.nara.common.config.SecurityProperties;
import id.bni.nara.common.constants.ErrorCodeEnum;
import id.bni.nara.common.exception.error.BusinessException;
import id.bni.nara.common.security.AuthPrincipal;
import id.bni.nara.common.security.JwtService;
import id.bni.nara.common.util.AccountMaskingUtil;
import id.bni.nara.common.util.CryptoHashUtil;
import id.bni.nara.common.util.WibTimeUtil;
import id.bni.nara.module.auth.model.constants.AuthSessionPolicyEnum;
import id.bni.nara.module.auth.model.constants.AuthTokenPrefixEnum;
import id.bni.nara.module.auth.model.constants.SecurityEventTypeEnum;
import id.bni.nara.module.auth.model.constants.UserStatusEnum;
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
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.Map;

@Slf4j
@Service
@RequiredArgsConstructor
public class AuthService {

    private final AppUserRepository appUserRepository;
    private final UserCredentialRepository userCredentialRepository;
    private final AuthSessionRepository authSessionRepository;
    private final PinVerificationService pinVerificationService;
    private final SecurityEventService securityEventService;
    private final JwtService jwtService;
    private final SecurityProperties securityProperties;

    @Transactional
    public AuthSessionData login(LoginRequest request, String ipAddress) {
        String deviceId = request.deviceId().trim();
        log.info("[AuthLogin] Initiating PIN login. Device ID: {}", deviceId);

        AppUser user = appUserRepository.findByEmailIgnoreCase(request.email().trim())
                .orElseThrow(() -> new BusinessException(ErrorCodeEnum.INVALID_CREDENTIALS));

        if (!UserStatusEnum.ACTIVE.name().equals(user.getStatus())) {
            throw new BusinessException(ErrorCodeEnum.INVALID_CREDENTIALS);
        }
        pinVerificationService.verifyPinOrThrow(user.getId(), request.pin(), null, null, ipAddress, true);

        AuthSessionData response = createSessionResponse(user, deviceId);
        log.info("[AuthLogin] PIN login successful. User ID: {}, Role: {}", user.getId(), user.getRole());
        return response;
    }

    @Transactional
    public AuthSessionData biometricLogin(BiometricLoginRequest request, String ipAddress) {
        String deviceId = request.deviceId().trim();
        String token = request.biometricToken().trim();
        log.info("[AuthBiometric] Initiating biometric login. Device ID: {}", deviceId);

        validateBiometricToken(token);

        String candidateHash = CryptoHashUtil.sha256Hex(deviceId + ":" + token);
        UserCredential matched = userCredentialRepository.findByBiometricTokenHash(candidateHash)
                .orElseThrow(() -> new BusinessException(ErrorCodeEnum.BIOMETRIC_DEVICE_NOT_ENROLLED));

        validatePinNotLocked(matched);

        AppUser user = appUserRepository.findById(matched.getUserId())
                .orElseThrow(() -> new BusinessException(ErrorCodeEnum.USER_NOT_FOUND));

        validateActiveUser(user);

        securityEventService.recordSecurityEvent(
                user.getId(), null, null,
                SecurityEventTypeEnum.LOGIN_BIOMETRIC.name(), ipAddress,
                Map.of("deviceId", deviceId)
        );

        AuthSessionData response = createSessionResponse(user, deviceId);
        log.info("[AuthBiometric] Biometric login successful. User ID: {}, Role: {}", user.getId(), user.getRole());
        return response;
    }

    @Transactional
    public void enrollBiometric(String userId, BiometricEnrollRequest request, String ipAddress) {
        String deviceId = request.deviceId().trim();
        log.info("[AuthBiometricEnroll] Enrolling biometric token. User ID: {}, Device ID: {}", userId, deviceId);

        UserCredential credential = userCredentialRepository.findByUserIdForUpdate(userId)
                .orElseThrow(() -> new BusinessException(ErrorCodeEnum.CREDENTIAL_NOT_FOUND));

        String hash = CryptoHashUtil.sha256Hex(deviceId + ":" + request.biometricToken().trim());
        credential.setBiometricTokenHash(hash);
        credential.setUpdatedAt(WibTimeUtil.nowWib());
        userCredentialRepository.save(credential);

        securityEventService.recordSecurityEvent(
                userId, null, null,
                SecurityEventTypeEnum.BIOMETRIC_ENROLLED.name(), ipAddress,
                Map.of("deviceId", deviceId)
        );
        log.info("[AuthBiometricEnroll] Biometric token enrolled successfully. User ID: {}", userId);
    }

    @Transactional(noRollbackFor = BusinessException.class)
    public RefreshTokenData refresh(RefreshTokenRequest request, String ipAddress) {
        String rawRefresh = request.refreshToken().trim();
        String hash = CryptoHashUtil.sha256Hex(rawRefresh);

        AuthSession existing = authSessionRepository.findByRefreshTokenHashForUpdate(hash)
                .orElseThrow(() -> new BusinessException(ErrorCodeEnum.INVALID_REFRESH_TOKEN));

        OffsetDateTime now = WibTimeUtil.nowWib();
        if (existing.getRevokedAt() != null) {
            log.warn("[AuthRefresh] Refresh token replay detected. Revoking all active sessions. User ID: {}, Session ID: {}",
                    existing.getUserId(), existing.getId());
            authSessionRepository.revokeAllActiveByUserId(existing.getUserId(), now);
            securityEventService.recordSecurityEvent(
                    existing.getUserId(), existing.getId(), null,
                    SecurityEventTypeEnum.REFRESH_REPLAY_DETECTED.name(), ipAddress, Map.of()
            );
            throw new BusinessException(ErrorCodeEnum.SESSION_INVALID);
        }
        if (existing.getExpiresAt().isBefore(now)) {
            throw new BusinessException(ErrorCodeEnum.REFRESH_TOKEN_EXPIRED);
        }

        AppUser user = appUserRepository.findById(existing.getUserId())
                .orElseThrow(() -> new BusinessException(ErrorCodeEnum.USER_NOT_FOUND));

        validateActiveUser(user);

        existing.setRevokedAt(now);
        authSessionRepository.save(existing);

        IssuedSession nextSession = createAndPersistSession(user, existing.getDeviceId(), now);
        String newAccessToken = jwtService.issueAccessToken(
                user.getId(),
                user.getEmail(),
                user.getRole(),
                nextSession.sessionId()
        );

        log.info("[AuthRefresh] Token rotated successfully. User ID: {}, New Session ID: {}",
                user.getId(), nextSession.sessionId());
        return new RefreshTokenData(newAccessToken, nextSession.rawRefreshToken());
    }

    @Transactional
    public void logout(AuthPrincipal principal, String ipAddress) {
        if (principal == null) {
            return;
        }
        log.info("[AuthLogout] Processing logout. User ID: {}, Session ID: {}",
                principal.userId(), principal.sessionId());

        OffsetDateTime now = WibTimeUtil.nowWib();
        if (principal.sessionId() != null) {
            authSessionRepository.findById(principal.sessionId()).ifPresent(session -> {
                if (session.getUserId().equals(principal.userId()) && session.getRevokedAt() == null) {
                    session.setRevokedAt(now);
                    authSessionRepository.save(session);
                }
            });
        }
        securityEventService.recordSecurityEvent(
                principal.userId(), principal.sessionId(), null,
                SecurityEventTypeEnum.LOGOUT.name(), ipAddress, Map.of()
        );
    }

    private void validateActiveUser(AppUser user) {
        if (!UserStatusEnum.ACTIVE.name().equals(user.getStatus())) {
            throw new BusinessException(ErrorCodeEnum.ACCOUNT_INACTIVE);
        }
    }

    private void validatePinNotLocked(UserCredential credential) {
        OffsetDateTime lockedUntil = credential.getPinLockedUntil();
        if (lockedUntil != null && lockedUntil.isAfter(WibTimeUtil.nowWib())) {
            log.warn("[AuthBiometric] Biometric login blocked because PIN is locked. User ID: {}",
                    credential.getUserId());
            throw new BusinessException(
                    ErrorCodeEnum.PIN_LOCKED,
                    Map.of("lockedUntil", WibTimeUtil.toIsoWib(lockedUntil))
            );
        }
    }

    private void validateBiometricToken(String token) {
        if (Boolean.TRUE.toString().equalsIgnoreCase(token)
                || Boolean.FALSE.toString().equalsIgnoreCase(token)
                || token.length() < AuthSessionPolicyEnum.MIN_BIOMETRIC_TOKEN_LENGTH.asInt()) {
            throw new BusinessException(ErrorCodeEnum.INVALID_BIOMETRIC_TOKEN);
        }
    }

    private AuthSessionData createSessionResponse(AppUser user, String deviceId) {
        OffsetDateTime now = WibTimeUtil.nowWib();
        IssuedSession issuedSession = createAndPersistSession(user, deviceId, now);

        String accessToken = jwtService.issueAccessToken(
                user.getId(),
                user.getEmail(),
                user.getRole(),
                issuedSession.sessionId()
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
        return new AuthSessionData(accessToken, issuedSession.rawRefreshToken(), jwtService.getAccessExpSeconds(), profile);
    }

    private IssuedSession createAndPersistSession(AppUser user, String deviceId, OffsetDateTime now) {
        String sessionId = AuthTokenPrefixEnum.SESSION_ID.getPrefix()
                + CryptoHashUtil.newUuid().substring(0, AuthSessionPolicyEnum.SESSION_UUID_LENGTH.asInt());
        String rawRefreshToken = CryptoHashUtil.randomTokenHex(AuthSessionPolicyEnum.REFRESH_TOKEN_BYTES.asInt());

        AuthSession session = new AuthSession();
        session.setId(sessionId);
        session.setUserId(user.getId());
        session.setDeviceId(deviceId);
        session.setRefreshTokenHash(CryptoHashUtil.sha256Hex(rawRefreshToken));
        session.setCreatedAt(now);
        session.setExpiresAt(now.plusDays(resolveRefreshExpDays()));
        authSessionRepository.save(session);

        return new IssuedSession(sessionId, rawRefreshToken);
    }

    private long resolveRefreshExpDays() {
        return securityProperties.refreshExpDays() > 0
                ? securityProperties.refreshExpDays()
                : AuthSessionPolicyEnum.DEFAULT_REFRESH_EXP_DAYS.getValue();
    }

    private record IssuedSession(String sessionId, String rawRefreshToken) {
    }
}
