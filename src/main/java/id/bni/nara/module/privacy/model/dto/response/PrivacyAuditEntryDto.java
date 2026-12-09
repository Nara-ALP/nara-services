package id.bni.nara.module.privacy.model.dto.response;

public record PrivacyAuditEntryDto(
        String id,
        String timestampLabel,
        String actionLabel
) {}
