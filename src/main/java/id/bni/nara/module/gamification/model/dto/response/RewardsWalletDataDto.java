package id.bni.nara.module.gamification.model.dto.response;

import java.util.List;

public record RewardsWalletDataDto(
        AssistantRpgProfileDto profile,
        List<QuestItemDto> quests,
        List<BadgeItemDto> badges,
        List<VoucherItemDto> vouchers
) {
}
