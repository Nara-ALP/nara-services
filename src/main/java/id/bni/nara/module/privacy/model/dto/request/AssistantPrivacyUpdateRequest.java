package id.bni.nara.module.privacy.model.dto.request;

public record AssistantPrivacyUpdateRequest(
        Boolean allowAnomalyAnalysis,
        Boolean allowWrappedAnalytics,
        Boolean allowQuestPersonalization
) {}
