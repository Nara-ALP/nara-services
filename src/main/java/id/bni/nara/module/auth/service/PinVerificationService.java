package id.bni.nara.module.auth.service;

import id.bni.nara.common.constants.ErrorCodeEnum;
import id.bni.nara.common.exception.error.BusinessException;
import id.bni.nara.common.util.WibTimeUtil;
import id.bni.nara.module.auth.model.constants.PinPolicyEnum;
import id.bni.nara.module.auth.model.constants.SecurityEventTypeEnum;
import id.bni.nara.module.auth.model.entity.UserCredential;
import id.bni.nara.module.auth.repository.AuthSessionRepository;
import id.bni.nara.module.auth.repository.UserCredentialRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.Map;

@Slf4j
@Service
@RequiredArgsConstructor
public class PinVerificationService {

    private final UserCredentialRepository userCredentialRepository;
    private final AuthSessionRepository authSessionRepository;
    private final SecurityEventService securityEventService;
    private final PasswordEncoder passwordEncoder;

    /**
     * Runs in REQUIRES_NEW so failed PIN counter updates and 3x lockout persist
     * even when the caller's financial transaction rolls back.
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW, noRollbackFor = BusinessException.class)
    public OffsetDateTime verifyPinOrThrow(
            String userId,
            String rawPin,
            String sessionId,
            String draftId,
            String ipAddress,
            boolean isLogin
    ) {
        PinVerificationContext context = new PinVerificationContext(userId, sessionId, draftId, ipAddress, isLogin);
        UserCredential credential = loadCredentialOrThrow(userId);
        OffsetDateTime now = WibTimeUtil.nowWib();

        validateNotLocked(credential, now);
        resetExpiredLockIfNeeded(credential, now);

        if (!passwordEncoder.matches(rawPin, credential.getPinHash())) {
            handleInvalidPin(credential, context, now);
        }

        handleValidPin(credential, context, now);
        return now;
    }

    private UserCredential loadCredentialOrThrow(String userId) {
        return userCredentialRepository.findByUserIdForUpdate(userId)
                .orElseThrow(() -> new BusinessException(ErrorCodeEnum.CREDENTIAL_NOT_FOUND));
    }

    private void validateNotLocked(UserCredential credential, OffsetDateTime now) {
        OffsetDateTime lockedUntil = credential.getPinLockedUntil();
        if (lockedUntil != null && lockedUntil.isAfter(now)) {
            log.warn("[PinVerification] PIN verification blocked because account is locked. User ID: {}",
                    credential.getUserId());
            throw new BusinessException(
                    ErrorCodeEnum.PIN_LOCKED,
                    Map.of("lockedUntil", WibTimeUtil.toIsoWib(lockedUntil))
            );
        }
    }

    private void resetExpiredLockIfNeeded(UserCredential credential, OffsetDateTime now) {
        OffsetDateTime lockedUntil = credential.getPinLockedUntil();
        if (lockedUntil != null && !lockedUntil.isAfter(now)) {
            credential.setPinFailedCount(0);
            credential.setPinLockedUntil(null);
        }
    }

    private void handleInvalidPin(
            UserCredential userCredential,
            PinVerificationContext pinVerificationContext,
            OffsetDateTime now
    ) {
        int failedCount = userCredential.getPinFailedCount() + 1;
        userCredential.setPinFailedCount(failedCount);
        userCredential.setUpdatedAt(now);

        if (failedCount >= PinPolicyEnum.MAX_FAILED_ATTEMPTS.getValue()) {
            lockCredentialAndThrow(userCredential, pinVerificationContext, now, failedCount);
        }

        userCredentialRepository.save(userCredential);
        int remaining = PinPolicyEnum.MAX_FAILED_ATTEMPTS.getValue() - failedCount;
        SecurityEventTypeEnum eventType = pinVerificationContext.isLogin()
                ? SecurityEventTypeEnum.LOGIN_FAILED
                : SecurityEventTypeEnum.PIN_FAILED;

        securityEventService.recordSecurityEvent(
                pinVerificationContext.userId(),
                pinVerificationContext.sessionId(),
                pinVerificationContext.draftId(),
                eventType.name(),
                pinVerificationContext.ipAddress(),
                "{\"remainingAttempts\":" + remaining + "}"
        );
        log.warn("[PinVerification] Invalid PIN entered. User ID: {}, Remaining attempts: {}",
                pinVerificationContext.userId(), remaining);

        throw new BusinessException(
                ErrorCodeEnum.INVALID_PIN,
                Map.of("remainingAttempts", remaining)
        );
    }

    private void lockCredentialAndThrow(
            UserCredential credential,
            PinVerificationContext context,
            OffsetDateTime now,
            int failedCount
    ) {
        OffsetDateTime lockedUntil = now.plusMinutes(PinPolicyEnum.LOCKOUT_MINUTES.getValue());
        credential.setPinLockedUntil(lockedUntil);
        userCredentialRepository.save(credential);
        authSessionRepository.revokeAllActiveByUserId(context.userId(), now);

        securityEventService.recordSecurityEvent(
                context.userId(),
                context.sessionId(),
                context.draftId(),
                SecurityEventTypeEnum.PIN_LOCKED.name(),
                context.ipAddress(),
                "{\"failedCount\":" + failedCount + "}"
        );
        log.warn("[PinVerification] Max PIN failures reached; locking PIN and revoking sessions. User ID: {}",
                context.userId());

        throw new BusinessException(
                ErrorCodeEnum.PIN_LOCKED,
                Map.of("lockedUntil", WibTimeUtil.toIsoWib(lockedUntil))
        );
    }

    private void handleValidPin(UserCredential credential, PinVerificationContext context, OffsetDateTime now) {
        credential.setPinFailedCount(0);
        credential.setPinLockedUntil(null);
        credential.setUpdatedAt(now);
        userCredentialRepository.save(credential);

        SecurityEventTypeEnum eventType = context.isLogin()
                ? SecurityEventTypeEnum.LOGIN_SUCCESS
                : SecurityEventTypeEnum.PIN_VERIFIED;

        securityEventService.recordSecurityEvent(
                context.userId(),
                context.sessionId(),
                context.draftId(),
                eventType.name(),
                context.ipAddress(),
                "{\"method\":\"PIN\"}"
        );
        log.info("[PinVerification] PIN verified successfully. User ID: {}, Event: {}",
                context.userId(), eventType.name());
    }

    private record PinVerificationContext(
            String userId,
            String sessionId,
            String draftId,
            String ipAddress,
            boolean isLogin
    ) {
    }
}
