package id.bni.nara.module.admin.model.dto.response;

public record SecurityEventItemDto(
        long id, String userId, String eventType, String ipAddress, String detailJson, String createdAt
) {}
