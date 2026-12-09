package id.bni.nara.module.admin.model.dto.response;

public record BadgeAdminDto(
        String badgeCode, String title, String description, String iconKey, String tier, String category,
        int defaultTarget, int xpBonus, boolean isActive, int unlockedCount,
        String createdAt, String updatedAt
) {}
