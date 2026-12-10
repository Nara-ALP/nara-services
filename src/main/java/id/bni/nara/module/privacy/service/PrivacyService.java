package id.bni.nara.module.privacy.service;

import id.bni.nara.common.util.WibTimeUtil;
import id.bni.nara.module.auth.service.SecurityEventService;
import id.bni.nara.module.privacy.mapper.PrivacyMapper;
import id.bni.nara.module.privacy.model.constants.PrivacyAuditEventEnum;
import id.bni.nara.module.privacy.model.dto.request.AssistantPrivacyUpdateRequest;
import id.bni.nara.module.privacy.model.dto.response.AssistantPrivacySettingsDto;
import id.bni.nara.module.privacy.model.entity.UserPrivacyConsent;
import id.bni.nara.module.privacy.repository.PrivacyAuditRepository;
import id.bni.nara.module.privacy.repository.UserPrivacyConsentRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.Map;
import java.util.function.Predicate;

@Slf4j
@Service
@RequiredArgsConstructor
public class PrivacyService {

    private final UserPrivacyConsentRepository consentRepository;
    private final PrivacyAuditRepository auditRepository;
    private final PrivacyMapper privacyMapper;
    private final SecurityEventService securityEventService;

    @Transactional(readOnly = true)
    public boolean isAnomalyAllowed(String userId) {
        return isAllowed(userId, UserPrivacyConsent::isAnomalyAllowed);
    }

    @Transactional(readOnly = true)
    public boolean isWrappedAllowed(String userId) {
        return isAllowed(userId, UserPrivacyConsent::isWrappedAllowed);
    }

    @Transactional(readOnly = true)
    public boolean isQuestAllowed(String userId) {
        return isAllowed(userId, UserPrivacyConsent::isQuestAllowed);
    }

    @Transactional(readOnly = true)
    public AssistantPrivacySettingsDto getSettings(String userId) {
        return privacyMapper.toSettingsDto(findOrDefault(userId), auditRepository.findRecentByUserId(userId));
    }

    @Transactional
    public AssistantPrivacySettingsDto updateSettings(String userId, AssistantPrivacyUpdateRequest request) {
        UserPrivacyConsent consent = findOrDefault(userId);
        privacyMapper.applyUpdate(request, consent);
        consent.setUpdatedAt(WibTimeUtil.nowWib());
        consent = consentRepository.save(consent);

        securityEventService.recordSecurityEvent(userId, PrivacyAuditEventEnum.PRIVACY_CONSENT_UPDATED.name(),
                Map.of(
                        "anomaly", consent.isAnomalyAllowed(),
                        "wrapped", consent.isWrappedAllowed(),
                        "quest", consent.isQuestAllowed()
                ));
        return privacyMapper.toSettingsDto(consent, auditRepository.findRecentByUserId(userId));
    }

    /** Only stamps an existing consent row (no row is created), then records the audit event. */
    @Transactional
    public AssistantPrivacySettingsDto clearMemory(String userId) {
        OffsetDateTime now = WibTimeUtil.nowWib();
        consentRepository.findById(userId).ifPresent(consent -> {
            consent.setMemoryClearedAt(now);
            consent.setUpdatedAt(now);
        });
        securityEventService.recordSecurityEvent(userId, PrivacyAuditEventEnum.AI_MEMORY_CLEARED.name(), Map.of());
        return getSettings(userId);
    }

    /** A customer without a consent row is treated as fully consenting. */
    private boolean isAllowed(String userId, Predicate<UserPrivacyConsent> flag) {
        return consentRepository.findById(userId).map(flag::test).orElse(true);
    }

    private UserPrivacyConsent findOrDefault(String userId) {
        return consentRepository.findById(userId).orElseGet(() -> new UserPrivacyConsent(userId));
    }
}
