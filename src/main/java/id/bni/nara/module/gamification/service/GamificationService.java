package id.bni.nara.module.gamification.service;

import id.bni.nara.common.constants.ErrorCodeEnum;
import id.bni.nara.common.exception.error.BusinessException;
import id.bni.nara.common.util.CryptoHashUtil;
import id.bni.nara.common.util.WibTimeUtil;
import id.bni.nara.module.gamification.mapper.GamificationMapper;
import id.bni.nara.module.gamification.model.constants.GamificationPolicyEnum;
import id.bni.nara.module.gamification.model.constants.QuestStatusEnum;
import id.bni.nara.module.gamification.model.constants.QuestTypeEnum;
import id.bni.nara.module.gamification.model.constants.VoucherStatusEnum;
import id.bni.nara.module.gamification.model.dto.response.AssistantRpgProfileDto;
import id.bni.nara.module.gamification.model.dto.response.BadgeItemDto;
import id.bni.nara.module.gamification.model.dto.response.QuestItemDto;
import id.bni.nara.module.gamification.model.dto.response.RewardsWalletDataDto;
import id.bni.nara.module.gamification.model.dto.response.VoucherItemDto;
import id.bni.nara.module.gamification.model.entity.RpgProfile;
import id.bni.nara.module.gamification.model.entity.UserBadge;
import id.bni.nara.module.gamification.model.entity.UserQuest;
import id.bni.nara.module.gamification.model.entity.UserVoucher;
import id.bni.nara.module.gamification.repository.RpgProfileRepository;
import id.bni.nara.module.gamification.repository.UserBadgeRepository;
import id.bni.nara.module.gamification.repository.UserQuestRepository;
import id.bni.nara.module.gamification.repository.UserVoucherRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Service
public class GamificationService {

    private final UserQuestRepository userQuestRepository;
    private final UserBadgeRepository userBadgeRepository;
    private final UserVoucherRepository userVoucherRepository;
    private final RpgProfileRepository rpgProfileRepository;
    private final ObjectMapper objectMapper;
    private final GamificationMapper gamificationMapper;

    @Autowired
    public GamificationService(
            UserQuestRepository userQuestRepository,
            UserBadgeRepository userBadgeRepository,
            UserVoucherRepository userVoucherRepository,
            RpgProfileRepository rpgProfileRepository,
            ObjectMapper objectMapper,
            GamificationMapper gamificationMapper
    ) {
        this.userQuestRepository = userQuestRepository;
        this.userBadgeRepository = userBadgeRepository;
        this.userVoucherRepository = userVoucherRepository;
        this.rpgProfileRepository = rpgProfileRepository;
        this.objectMapper = objectMapper;
        this.gamificationMapper = gamificationMapper;
    }

    public GamificationService(
            UserQuestRepository userQuestRepository,
            UserBadgeRepository userBadgeRepository,
            UserVoucherRepository userVoucherRepository,
            RpgProfileRepository rpgProfileRepository,
            ObjectMapper objectMapper
    ) {
        this(
                userQuestRepository,
                userBadgeRepository,
                userVoucherRepository,
                rpgProfileRepository,
                objectMapper,
                new GamificationMapper(objectMapper)
        );
    }

    @Transactional(readOnly = true)
    public RewardsWalletDataDto getRewardsWallet(String userId) {
        AssistantRpgProfileDto profile = loadProfile(userId);
        List<QuestItemDto> quests = loadQuests(userId);
        List<BadgeItemDto> badges = loadBadges(userId);
        List<VoucherItemDto> vouchers = loadVouchers(userId);
        return new RewardsWalletDataDto(profile, quests, badges, vouchers);
    }

    @Transactional
    public QuestItemDto acceptQuest(String userId, String questId) {
        UserQuest quest = findQuestForUpdate(userId, questId);
        if (QuestStatusEnum.OFFERED.name().equals(quest.getStatus())) {
            OffsetDateTime now = WibTimeUtil.nowWib();
            if (isExpired(quest, now)) {
                throw new BusinessException(HttpStatus.UNPROCESSABLE_CONTENT, ErrorCodeEnum.VALIDATION_ERROR,
                        "Quest ini sudah berakhir dan tidak bisa diterima lagi.");
            }
            quest.setStatus(QuestStatusEnum.ACTIVE.name());
            if (QuestTypeEnum.SPEND_CAP.name().equals(quest.getQuestType())) {
                refreshSpendFromLedger(userId, quest, now);
            }
        }
        return loadQuests(userId).stream()
                .filter(q -> q.id().equals(questId))
                .findFirst()
                .orElseThrow();
    }

    @Transactional
    public RewardsWalletDataDto claimQuestReward(String userId, String questId) {
        UserQuest quest = findQuestForUpdate(userId, questId);

        String status = quest.getStatus();
        if (QuestStatusEnum.CLAIMED.name().equals(status)) {
            throw new BusinessException(ErrorCodeEnum.DUPLICATE_TRANSACTION, "Hadiah quest ini sudah pernah diklaim.");
        }
        if (QuestStatusEnum.OFFERED.name().equals(status)) {
            throw new BusinessException(HttpStatus.UNPROCESSABLE_CONTENT, ErrorCodeEnum.VALIDATION_ERROR,
                    "Terima quest terlebih dahulu sebelum mengklaim hadiah.");
        }

        OffsetDateTime now = WibTimeUtil.nowWib();
        if (QuestTypeEnum.SPEND_CAP.name().equals(quest.getQuestType()) && isExpired(quest, now)) {
            // The cap is judged on the whole period, so recount it from the ledger before paying out.
            refreshSpendFromLedger(userId, quest, quest.getExpiresAt());
        }
        String rejection = claimRejection(quest, now);
        if (rejection != null) {
            throw new BusinessException(HttpStatus.UNPROCESSABLE_CONTENT, ErrorCodeEnum.VALIDATION_ERROR, rejection);
        }

        quest.setStatus(QuestStatusEnum.CLAIMED.name());
        quest.setClaimedAt(now);

        int xpGain = GamificationPolicyEnum.QUEST_CLAIM_XP.getValue();
        String rewardBadgeCode = quest.getRewardBadgeCode();
        if (rewardBadgeCode != null && !rewardBadgeCode.isBlank()) {
            UserBadge badge = userBadgeRepository.findByUserIdAndBadgeCodeForUpdate(userId, rewardBadgeCode)
                    .orElse(null);
            if (badge != null && !badge.isUnlockedBadge()) {
                badge.setProgressCurrent(badge.getProgressTarget());
                badge.setIsUnlocked(1);
                badge.setUnlockedAt(now);
                xpGain += GamificationPolicyEnum.BADGE_UNLOCK_XP.getValue();
            }
        }

        awardHealthyXp(userId, xpGain, now);

        UserVoucher voucher = new UserVoucher();
        voucher.setId(GamificationPolicyEnum.VOUCHER_ID_PREFIX + CryptoHashUtil.newUuid().substring(0, 8));
        voucher.setUserId(userId);
        voucher.setSourceQuestId(questId);
        voucher.setTitle(quest.getRewardVoucherTitle());
        voucher.setMerchantScope(GamificationPolicyEnum.DEFAULT_MERCHANT_SCOPE);
        voucher.setDiscountAmount(quest.getRewardDiscountAmount());
        voucher.setStatus(VoucherStatusEnum.AVAILABLE.name());
        voucher.setExpiresAt(now.plusDays(GamificationPolicyEnum.VOUCHER_VALIDITY_DAYS.getValue()));
        voucher.setCreatedAt(now);
        try {
            // Flush now so a unique-constraint violation surfaces here, not at commit.
            userVoucherRepository.saveAndFlush(voucher);
        } catch (DataIntegrityViolationException ex) {
            throw new BusinessException(ErrorCodeEnum.DUPLICATE_TRANSACTION, "Voucher quest sudah pernah diterbitkan.");
        }

        return getRewardsWallet(userId);
    }

    @Transactional
    public VoucherItemDto redeemVoucher(String userId, String voucherId) {
        UserVoucher voucher = userVoucherRepository.findByIdAndUserIdForUpdate(voucherId, userId)
                .orElseThrow(() -> new BusinessException(
                        HttpStatus.NOT_FOUND, ErrorCodeEnum.RECIPIENT_NOT_FOUND, "Voucher tidak ditemukan."));
        if (VoucherStatusEnum.USED.name().equals(voucher.getStatus())) {
            throw new BusinessException(ErrorCodeEnum.DUPLICATE_TRANSACTION, "Voucher ini sudah pernah digunakan.");
        }
        OffsetDateTime now = WibTimeUtil.nowWib();
        if (voucher.getExpiresAt() != null && !now.isBefore(voucher.getExpiresAt())) {
            throw new BusinessException(HttpStatus.UNPROCESSABLE_CONTENT, ErrorCodeEnum.VALIDATION_ERROR,
                    "Voucher ini sudah kedaluwarsa.");
        }
        voucher.setStatus(VoucherStatusEnum.USED.name());
        voucher.setUsedAt(now);
        return gamificationMapper.toVoucherDto(voucher);
    }

    @Transactional
    public RewardsWalletDataDto updatePinnedBadges(String userId, List<String> pinnedBadgeIds) {
        List<String> requested = pinnedBadgeIds == null ? List.of() : pinnedBadgeIds;
        if (requested.size() > GamificationPolicyEnum.MAX_PINNED_BADGES.getValue()) {
            throw new BusinessException(ErrorCodeEnum.VALIDATION_ERROR, "Maksimal hanya 3 badge yang dapat dipajang di Beranda.");
        }
        List<String> unlockedIds = userBadgeRepository.findUnlockedIdsByUserId(userId);
        for (String id : requested) {
            if (!unlockedIds.contains(id)) {
                throw new BusinessException(ErrorCodeEnum.VALIDATION_ERROR,
                        "Hanya badge yang sudah terbuka milikmu yang boleh dipajang: " + id);
            }
        }
        String json = objectMapper.writeValueAsString(requested);
        rpgProfileRepository.findById(userId).ifPresent(profile -> {
            profile.setPinnedBadgeIdsJson(json);
            profile.setUpdatedAt(WibTimeUtil.nowWib());
        });
        return getRewardsWallet(userId);
    }

    public List<QuestItemDto> loadQuests(String userId) {
        OffsetDateTime now = WibTimeUtil.nowWib();
        Map<String, String> badgeTitleByCode = new HashMap<>();
        for (UserBadge badge : userBadgeRepository.findAllByUserIdOrdered(userId)) {
            badgeTitleByCode.put(badge.getBadgeCode(), badge.getTitle());
        }
        return userQuestRepository.findByUserIdOrderByCreatedAtAsc(userId).stream()
                .map(quest -> {
                    boolean claimable = (QuestStatusEnum.ACTIVE.name().equals(quest.getStatus())
                            || QuestStatusEnum.COMPLETED.name().equals(quest.getStatus()))
                            && claimRejection(quest, now) == null;
                    return gamificationMapper.toQuestDto(quest, badgeTitleByCode, now, claimable, isExpired(quest, now));
                })
                .toList();
    }

    private static String claimRejection(UserQuest quest, OffsetDateTime now) {
        if (QuestTypeEnum.SPEND_CAP.name().equals(quest.getQuestType())) {
            if (!isExpired(quest, now)) {
                return "Quest batas belanja baru bisa diklaim setelah periodenya berakhir ("
                        + WibTimeUtil.formatShortDate(quest.getExpiresAt()) + ").";
            }
            if (GamificationMapper.toLong(quest.getCurrentSpend()) > GamificationMapper.toLong(quest.getTargetLimit())) {
                return "Pengeluaran sudah melebihi batas belanja quest ini.";
            }
            return null;
        }
        int targetCount = GamificationMapper.toInt(quest.getTargetCount());
        int currentCount = GamificationMapper.toInt(quest.getCurrentCount());
        return currentCount < targetCount
                ? "Progres aktivitas belum mencapai target (" + currentCount + "/" + targetCount + ")."
                : null;
    }

    private static boolean isExpired(UserQuest quest, OffsetDateTime now) {
        return quest.getExpiresAt() != null && !now.isBefore(quest.getExpiresAt());
    }

    private void refreshSpendFromLedger(String userId, UserQuest quest, OffsetDateTime until) {
        if (quest.getCreatedAt() == null || until == null) {
            return;
        }
        BigDecimal ledgerSpend = userQuestRepository.sumSpendInWindow(
                userId, quest.getCategoryCode(), quest.getCreatedAt(), until);
        BigDecimal stored = quest.getCurrentSpend() == null ? BigDecimal.ZERO : quest.getCurrentSpend();
        if (ledgerSpend != null && ledgerSpend.compareTo(stored) > 0) {
            quest.setCurrentSpend(ledgerSpend);
        }
    }

    private UserQuest findQuestForUpdate(String userId, String questId) {
        return userQuestRepository.findByIdAndUserIdForUpdate(questId, userId)
                .orElseThrow(() -> new BusinessException(
                        HttpStatus.NOT_FOUND, ErrorCodeEnum.RECIPIENT_NOT_FOUND, "Quest tidak ditemukan."));
    }

    private void awardHealthyXp(String userId, int xpDelta, OffsetDateTime now) {
        RpgProfile profile = rpgProfileRepository.findByUserIdForUpdate(userId).orElse(null);
        if (profile == null) {
            return;
        }
        int level = GamificationMapper.toInt(profile.getRpgLevel());
        int xp = GamificationMapper.toInt(profile.getXp()) + xpDelta;
        int nextLevelXp = GamificationMapper.toInt(profile.getNextLevelXp());

        while (xp >= nextLevelXp) {
            xp -= nextLevelXp;
            level += 1;
            nextLevelXp += GamificationPolicyEnum.LEVEL_UP_XP_STEP.getValue();
        }

        profile.setRpgLevel(level);
        profile.setXp(xp);
        profile.setNextLevelXp(nextLevelXp);
        profile.setUpdatedAt(now);
    }

    private AssistantRpgProfileDto loadProfile(String userId) {
        RpgProfile profile = rpgProfileRepository.findById(userId).orElse(null);
        if (profile == null) {
            return gamificationMapper.toDefaultRpgProfileDto();
        }
        return gamificationMapper.toRpgProfileDto(profile, currentStreak(userId));
    }

    private int currentStreak(String userId) {
        LocalDate today = WibTimeUtil.nowWib().toLocalDate();
        List<LocalDate> days = rpgProfileRepository
                .findActiveDaysWibSince(userId, WibTimeUtil.nowWib().minusDays(GamificationPolicyEnum.STREAK_LOOKBACK_DAYS.getValue()))
                .stream().map(LocalDate::parse).toList();
        return countStreak(days, today);
    }

    public static int countStreak(List<LocalDate> daysDesc, LocalDate today) {
        if (daysDesc.isEmpty() || daysDesc.getFirst().isBefore(today.minusDays(1))) {
            return 0;
        }
        int streak = 1;
        for (int i = 1; i < daysDesc.size(); i++) {
            if (!daysDesc.get(i).equals(daysDesc.get(i - 1).minusDays(1))) {
                break;
            }
            streak++;
        }
        return streak;
    }

    private List<BadgeItemDto> loadBadges(String userId) {
        return userBadgeRepository.findAllByUserIdOrdered(userId).stream()
                .map(gamificationMapper::toBadgeDto)
                .toList();
    }

    private List<VoucherItemDto> loadVouchers(String userId) {
        return userVoucherRepository.findByUserIdOrderByCreatedAtDesc(userId).stream()
                .map(gamificationMapper::toVoucherDto)
                .toList();
    }
}
