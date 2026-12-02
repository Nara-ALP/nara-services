package id.bni.nara.modules.gamification;

import id.bni.nara.common.api.ApiResponse;
import id.bni.nara.common.security.AuthPrincipal;
import id.bni.nara.modules.gamification.GamificationDtos.*;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/assistant")
@Tag(name = "Gamification & Rewards (MVP-06)", description = "RPG Profile, Dual-Track Quest, 3 Pinned Badges, & Reward Voucher")
public class GamificationController {

    private final GamificationService gamificationService;

    public GamificationController(GamificationService gamificationService) {
        this.gamificationService = gamificationService;
    }

    @GetMapping("/rewards")
    @Operation(summary = "Ambil RPG profile, daftar quest, badges, dan vouchers milik nasabah")
    public ApiResponse<RewardsWalletDataDto> getRewards(@AuthenticationPrincipal AuthPrincipal principal) {
        return ApiResponse.ok(gamificationService.getRewardsWallet(principal.userId()));
    }

    @PostMapping("/quests/{questId}/accept")
    @Operation(summary = "Aktifkan quest dari OFFERED menjadi ACTIVE")
    public ApiResponse<QuestItemDto> acceptQuest(
            @AuthenticationPrincipal AuthPrincipal principal,
            @PathVariable String questId
    ) {
        return ApiResponse.ok("Quest diaktifkan", gamificationService.acceptQuest(principal.userId(), questId));
    }

    @PostMapping("/quests/{questId}/claim")
    @Operation(summary = "Klaim hadiah quest yang memenuhi target (anti double-claim)")
    public ApiResponse<RewardsWalletDataDto> claimQuest(
            @AuthenticationPrincipal AuthPrincipal principal,
            @PathVariable String questId
    ) {
        return ApiResponse.ok("Hadiah quest berhasil diklaim", gamificationService.claimQuestReward(principal.userId(), questId));
    }

    @PostMapping("/vouchers/{voucherId}/redeem")
    @Operation(summary = "Tandai voucher sebagai USED")
    public ApiResponse<VoucherItemDto> redeemVoucher(
            @AuthenticationPrincipal AuthPrincipal principal,
            @PathVariable String voucherId
    ) {
        return ApiResponse.ok("Voucher berhasil digunakan", gamificationService.redeemVoucher(principal.userId(), voucherId));
    }

    @PutMapping("/profile/badges")
    @Operation(summary = "Perbarui maksimal 3 badge favorit yang dipajang di Beranda")
    public ApiResponse<RewardsWalletDataDto> updatePinnedBadges(
            @AuthenticationPrincipal AuthPrincipal principal,
            @Valid @RequestBody UpdatePinnedBadgesRequest request
    ) {
        return ApiResponse.ok("Rak pajangan badge diperbarui",
                gamificationService.updatePinnedBadges(principal.userId(), request.pinnedBadgeIds()));
    }
}
