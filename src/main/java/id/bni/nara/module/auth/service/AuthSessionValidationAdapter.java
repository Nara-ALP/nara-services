package id.bni.nara.module.auth.service;

import id.bni.nara.common.constants.ErrorCodeEnum;
import id.bni.nara.common.exception.error.BusinessException;
import id.bni.nara.common.security.AuthPrincipal;
import id.bni.nara.common.security.SessionValidationPort;
import id.bni.nara.common.util.WibTimeUtil;
import id.bni.nara.module.auth.model.constants.UserStatusEnum;
import id.bni.nara.module.auth.model.entity.AppUser;
import id.bni.nara.module.auth.model.entity.AuthSession;
import id.bni.nara.module.auth.repository.AppUserRepository;
import id.bni.nara.module.auth.repository.AuthSessionRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * Auth-module adapter implementing {@link SessionValidationPort} against {@code AUTH_SESSIONS} and {@code USERS}.
 */
@Component
@RequiredArgsConstructor
public class AuthSessionValidationAdapter implements SessionValidationPort {

    private final AuthSessionRepository authSessionRepository;
    private final AppUserRepository appUserRepository;

    @Override
    public void validateActiveSessionAndUser(AuthPrincipal principal) {
        if (principal == null || principal.sessionId() == null || principal.sessionId().isBlank()) {
            throw new BusinessException(ErrorCodeEnum.SESSION_INVALID);
        }

        AuthSession session = authSessionRepository.findById(principal.sessionId())
                .orElseThrow(() -> new BusinessException(ErrorCodeEnum.SESSION_INVALID));

        if (!session.getUserId().equals(principal.userId())
                || session.getRevokedAt() != null
                || session.getExpiresAt().isBefore(WibTimeUtil.nowWib())) {
            throw new BusinessException(ErrorCodeEnum.SESSION_INVALID);
        }

        AppUser user = appUserRepository.findById(principal.userId())
                .orElseThrow(() -> new BusinessException(ErrorCodeEnum.SESSION_INVALID));

        if (!UserStatusEnum.ACTIVE.name().equals(user.getStatus())) {
            throw new BusinessException(ErrorCodeEnum.ACCOUNT_INACTIVE);
        }
    }
}
