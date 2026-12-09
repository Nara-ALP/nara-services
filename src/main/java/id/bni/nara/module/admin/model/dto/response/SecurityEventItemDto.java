package id.bni.nara.module.admin.model.dto.response;

import tools.jackson.databind.JsonNode;

/**
 * Original fields: id, userId, eventType, ipAddress, detailJson (raw JSON string), createdAt.
 * Added for Web Admin: actorName (USERS.full_name), summary (short Indonesian label), details (parsed detailJson).
 */
public record SecurityEventItemDto(
        long id, String userId, String eventType, String ipAddress, String detailJson, String createdAt,
        String actorName, String summary, JsonNode details
) {}
