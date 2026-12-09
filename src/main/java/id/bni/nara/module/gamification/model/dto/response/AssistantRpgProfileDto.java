package id.bni.nara.module.gamification.model.dto.response;

import java.util.List;

public record AssistantRpgProfileDto(
        int level,
        int xp,
        int nextLevelXp,
        int streakDays,
        List<String> pinnedBadgeIds,
        FinancialClassDto financialClass
) {
}
