package id.bni.nara.module.privacy.model.dto.response;

import java.util.List;

public record AssistantPrivacySettingsDto(
        boolean allowAnomalyAnalysis,
        boolean allowWrappedAnalytics,
        boolean allowQuestPersonalization,
        String lastConsentUpdatedAt,
        String consentVersion,
        List<PrivacyAuditEntryDto> auditTrail
) {}
