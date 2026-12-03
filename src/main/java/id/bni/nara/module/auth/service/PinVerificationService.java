package id.bni.nara.module.auth.service;

import id.bni.nara.common.constants.ErrorCodeEnum;
import id.bni.nara.common.exception.error.BusinessException;
import id.bni.nara.common.util.WibTimeUtil;
import id.bni.nara.module.auth.model.entity.UserCredential;
import id.bni.nara.module.auth.repository.AuthSessionRepository;
import id.bni.nara.module.auth.repository.UserCredentialRepository;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.Map;

@Service
public class PinVerificationService {

    public static final int MAX_FAILED_ATTEMPTS = 3;
    public static final int LOCKOUT_MINUTES = 15;

    private final UserCredentialRepository credentialRepository;
    private final AuthSessionRepository sessionRepository;
    private final SecurityEventService securityEventService;
    private final PasswordEncoder passwordEncoder;

    public PinVerificationService(
            UserCredentialRepository credentialRepository,
            AuthSessionRepository sessionRepository,
            SecurityEventService securityEventService,
            PasswordEncoder passwordEncoder
    ) {
        this.credentialRepository = credentialRepository;
        this.sessionRepository = sessionRepository;
        this.securityEventService = securityEventService;
        this.passwordEncoder = passwordEncoder;
    }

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
        UserCredential cred = credentialRepository.findByUserIdForUpdate(userId)
                .orElseThrow(() -> new BusinessException(ErrorCodeEnum.UNAUTHORIZED, "Kredensial pengguna tidak ditemukan."));

        OffsetDateTime now = WibTimeUtil.nowWib();
        if (cred.getPinLockedUntil() != null && cred.getPinLockedUntil().isAfter(now)) {
            throw new BusinessException(
                    ErrorCodeEnum.PIN_LOCKED,
                    "PIN kamu diblokir sementara karena 3 kali salah input. Coba lagi dalam 15 menit.",
                    Map.of("lockedUntil", WibTimeUtil.toIsoWib(cred.getPinLockedUntil()))
            );
        }

        if (cred.getPinLockedUntil() != null && !cred.getPinLockedUntil().isAfter(now)) {
            cred.setPinFailedCount(0);
            cred.setPinLockedUntil(null);
        }

        if (!passwordEncoder.matches(rawPin, cred.getPinHash())) {
            int nextFailed = cred.getPinFailedCount() + 1;
            cred.setPinFailedCount(nextFailed);
            cred.setUpdatedAt(now);

            if (nextFailed >= MAX_FAILED_ATTEMPTS) {
                OffsetDateTime lockedUntil = now.plusMinutes(LOCKOUT_MINUTES);
                cred.setPinLockedUntil(lockedUntil);
                credentialRepository.save(cred);
                sessionRepository.revokeAllActiveByUserId(userId, now);
                securityEventService.log(userId, sessionId, draftId, "PIN_LOCKED", ipAddress,
                        "{\"failedCount\":" + nextFailed + "}");
                throw new BusinessException(
                        ErrorCodeEnum.PIN_LOCKED,
                        "PIN kamu diblokir sementara karena 3 kali salah input. Coba lagi dalam 15 menit.",
                        Map.of("lockedUntil", WibTimeUtil.toIsoWib(lockedUntil))
                );
            }

            credentialRepository.save(cred);
            int remaining = MAX_FAILED_ATTEMPTS - nextFailed;
            securityEventService.log(userId, sessionId, draftId,
                    isLogin ? "LOGIN_FAILED" : "PIN_FAILED",
                    ipAddress,
                    "{\"remainingAttempts\":" + remaining + "}");
            throw new BusinessException(
                    ErrorCodeEnum.INVALID_PIN,
                    "PIN yang kamu masukkan salah. Sisa percobaan: " + remaining + " kali.",
                    Map.of("remainingAttempts", remaining)
            );
        }

        cred.setPinFailedCount(0);
        cred.setPinLockedUntil(null);
        cred.setUpdatedAt(now);
        credentialRepository.save(cred);
        securityEventService.log(userId, sessionId, draftId,
                isLogin ? "LOGIN_SUCCESS" : "PIN_VERIFIED",
                ipAddress,
                "{\"method\":\"PIN\"}");
        return now;
    }
}
