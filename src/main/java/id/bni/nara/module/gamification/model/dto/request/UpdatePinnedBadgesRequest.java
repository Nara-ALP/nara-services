package id.bni.nara.module.gamification.model.dto.request;

import java.util.List;

public record UpdatePinnedBadgesRequest(
        List<String> pinnedBadgeIds
) {
}
