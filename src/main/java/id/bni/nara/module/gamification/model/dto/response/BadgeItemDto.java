package id.bni.nara.module.gamification.model.dto.response;

public record BadgeItemDto(
        String id,
        String title,
        String description,
        String iconKey,
        String tier,
        String category,
        int progressCurrent,
        int progressTarget,
        boolean unlocked,
        String unlockedAtLabel
) {
}
