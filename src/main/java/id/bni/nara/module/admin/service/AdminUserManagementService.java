package id.bni.nara.module.admin.service;

import id.bni.nara.common.constants.ErrorCodeEnum;
import id.bni.nara.common.exception.error.BusinessException;
import id.bni.nara.common.util.WibTimeUtil;
import id.bni.nara.module.admin.model.constants.AdminAuditEventSummaryEnum;
import id.bni.nara.module.admin.model.dto.request.UpdateUserStatusRequest;
import id.bni.nara.module.admin.model.dto.response.UserStatusUpdateResultDto;
import id.bni.nara.module.admin.support.AdminSupport;
import id.bni.nara.module.auth.model.constants.UserRoleEnum;
import id.bni.nara.module.auth.model.constants.UserStatusEnum;
import id.bni.nara.module.auth.model.entity.AppUser;
import id.bni.nara.module.auth.repository.AppUserRepository;
import id.bni.nara.module.auth.repository.AuthSessionRepository;
import id.bni.nara.module.auth.repository.UserCredentialRepository;
import id.bni.nara.module.auth.service.SecurityEventService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Focused service for Admin customer status updates and PIN lockout resets (extracted from AdminService per SRP).
 */
@Service
@RequiredArgsConstructor
public class AdminUserManagementService {

    private final AppUserRepository appUserRepository;
    private final UserCredentialRepository userCredentialRepository;
    private final AuthSessionRepository authSessionRepository;
    private final SecurityEventService securityEventService;

    @Transactional
    public UserStatusUpdateResultDto updateUserStatus(
            String adminId, String targetUserId, UpdateUserStatusRequest req
    ) {
        String requestedStatus = req.effectiveStatus();
        boolean unlockPin = req.effectiveUnlockPin();
        if (requestedStatus == null && !unlockPin) {
            throw AdminSupport.invalid("status", "Isi status/accountStatus atau set unlockPin/resetPinLockout.");
        }
        if (adminId != null && adminId.equals(targetUserId)) {
            throw AdminSupport.invalid("userId", "Admin tidak dapat mengubah status akunnya sendiri.");
        }

        OffsetDateTime now = WibTimeUtil.nowWib();

        AppUser user = appUserRepository.findById(targetUserId)
                .orElseThrow(() -> new BusinessException(
                        HttpStatus.NOT_FOUND, ErrorCodeEnum.RECIPIENT_NOT_FOUND, "Pengguna tidak ditemukan."));
        if (UserRoleEnum.ADMIN.name().equals(user.getRole())) {
            throw new BusinessException(HttpStatus.FORBIDDEN, ErrorCodeEnum.FORBIDDEN,
                    "Status akun ADMIN tidak dapat diubah dari portal.");
        }
        String previousStatus = user.getStatus();
        String finalStatus = requestedStatus != null ? requestedStatus : previousStatus;
        user.setStatus(finalStatus);
        user.setUpdatedAt(now);

        if (unlockPin) {
            userCredentialRepository.findById(targetUserId).ifPresent(credential -> {
                credential.setPinFailedCount(0);
                credential.setPinLockedUntil(null);
                credential.setUpdatedAt(now);
            });
        }
        if (!UserStatusEnum.ACTIVE.name().equals(finalStatus)) {
            authSessionRepository.revokeAllActiveByUserId(targetUserId, now);
        }

        Map<String, Object> detail = new LinkedHashMap<>();
        detail.put("adminId", adminId);
        detail.put("status", finalStatus);
        detail.put("unlockPin", unlockPin);
        detail.put("adminUserId", adminId);
        detail.put("targetUserId", targetUserId);
        if (req.reason() != null) {
            detail.put("reason", req.reason());
        }
        Map<String, Object> changes = new LinkedHashMap<>();
        AdminSupport.putChange(changes, "accountStatus", previousStatus, finalStatus);
        if (unlockPin) {
            changes.put("pinLockout", Map.of("from", "RESET_REQUESTED", "to", "CLEARED"));
        }
        detail.put("changes", changes);
        securityEventService.recordSecurityEvent(
                targetUserId,
                AdminAuditEventSummaryEnum.ADMIN_STATUS_UPDATED.name(),
                detail
        );
        return new UserStatusUpdateResultDto(targetUserId, finalStatus, unlockPin);
    }
}
