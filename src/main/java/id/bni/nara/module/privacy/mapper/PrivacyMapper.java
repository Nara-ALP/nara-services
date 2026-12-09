package id.bni.nara.module.privacy.mapper;

import id.bni.nara.common.util.WibTimeUtil;
import id.bni.nara.module.privacy.model.constants.PrivacyAuditEventEnum;
import id.bni.nara.module.privacy.model.dto.request.AssistantPrivacyUpdateRequest;
import id.bni.nara.module.privacy.model.dto.response.AssistantPrivacySettingsDto;
import id.bni.nara.module.privacy.model.dto.response.PrivacyAuditEntryDto;
import id.bni.nara.module.privacy.model.entity.UserPrivacyConsent;
import id.bni.nara.module.privacy.repository.PrivacyAuditRepository.AuditRow;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
public class PrivacyMapper {

    /**
     * {@code consent} may be an unsaved default (customer without a row): then updatedAt is null and "now" is shown.
     * An empty audit trail is replaced by a single "initial consent" entry.
     */
    public AssistantPrivacySettingsDto toSettingsDto(UserPrivacyConsent consent, List<AuditRow> auditRows) {
        String updatedAtLabel = WibTimeUtil.formatDateTimeWib(
                consent.getUpdatedAt() != null ? consent.getUpdatedAt() : WibTimeUtil.nowWib()
        );
        List<PrivacyAuditEntryDto> auditTrail = auditRows.isEmpty()
                ? List.of(initialAuditEntry(consent.getConsentVersion(), updatedAtLabel))
                : auditRows.stream().map(this::toAuditEntryDto).toList();

        return new AssistantPrivacySettingsDto(
                consent.isAnomalyAllowed(),
                consent.isWrappedAllowed(),
                consent.isQuestAllowed(),
                updatedAtLabel,
                consent.getConsentVersion(),
                auditTrail
        );
    }

    public PrivacyAuditEntryDto toAuditEntryDto(AuditRow row) {
        return new PrivacyAuditEntryDto(
                "aud_" + row.id(),
                WibTimeUtil.formatDateTimeWib(row.createdAt()),
                PrivacyAuditEventEnum.from(row.eventType()).getActionLabel()
        );
    }

    /** Null request fields keep the current value. */
    public void applyUpdate(AssistantPrivacyUpdateRequest request, UserPrivacyConsent consent) {
        if (request.allowAnomalyAnalysis() != null) {
            consent.setAllowAnomalyAnalysis(toFlag(request.allowAnomalyAnalysis()));
        }
        if (request.allowWrappedAnalytics() != null) {
            consent.setAllowWrappedAnalytics(toFlag(request.allowWrappedAnalytics()));
        }
        if (request.allowQuestPersonalization() != null) {
            consent.setAllowQuestPersonalization(toFlag(request.allowQuestPersonalization()));
        }
    }

    private static PrivacyAuditEntryDto initialAuditEntry(String consentVersion, String timestampLabel) {
        return new PrivacyAuditEntryDto(
                "aud_init", timestampLabel, "Persetujuan awal Sahabat Wondr (" + consentVersion + ") aktif"
        );
    }

    private static int toFlag(boolean value) {
        return value ? 1 : 0;
    }
}
