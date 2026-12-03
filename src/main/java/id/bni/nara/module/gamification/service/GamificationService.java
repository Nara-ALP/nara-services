package id.bni.nara.module.gamification.service;

import id.bni.nara.common.constants.ErrorCodeEnum;
import id.bni.nara.common.exception.error.BusinessException;
import id.bni.nara.common.util.CryptoHashUtil;
import id.bni.nara.common.util.WibTimeUtil;
import id.bni.nara.module.gamification.model.dto.response.AssistantRpgProfileDto;
import id.bni.nara.module.gamification.model.dto.response.BadgeItemDto;
import id.bni.nara.module.gamification.model.dto.response.FinancialClassDto;
import id.bni.nara.module.gamification.model.dto.response.QuestItemDto;
import id.bni.nara.module.gamification.model.dto.response.RewardsWalletDataDto;
import id.bni.nara.module.gamification.model.dto.response.VoucherItemDto;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.OffsetDateTime;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;

@Service
public class GamificationService {

    private static final int QUEST_CLAIM_XP = 150;
    private static final int BADGE_UNLOCK_XP = 25;

    private final JdbcTemplate jdbcTemplate;
    private final ObjectMapper objectMapper;

    public GamificationService(JdbcTemplate jdbcTemplate, ObjectMapper objectMapper) {
        this.jdbcTemplate = jdbcTemplate;
        this.objectMapper = objectMapper;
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
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                "SELECT id, status FROM USER_QUESTS WHERE id = ? AND user_id = ? FOR UPDATE",
                questId, userId
        );
        if (rows.isEmpty()) {
            throw new BusinessException(HttpStatus.NOT_FOUND, ErrorCodeEnum.RECIPIENT_NOT_FOUND, "Quest tidak ditemukan.");
        }
        String status = String.valueOf(rows.getFirst().get("STATUS"));
        if ("OFFERED".equals(status)) {
            jdbcTemplate.update("UPDATE USER_QUESTS SET status = 'ACTIVE' WHERE id = ? AND user_id = ?", questId, userId);
        }
        return loadQuests(userId).stream()
                .filter(q -> q.id().equals(questId))
                .findFirst()
                .orElseThrow();
    }

    @Transactional
    public RewardsWalletDataDto claimQuestReward(String userId, String questId) {
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                """
                SELECT id, quest_type, category_code, title, target_limit, current_spend,
                       target_count, current_count, status, reward_badge_code,
                       reward_voucher_title, reward_discount_amount
                FROM USER_QUESTS
                WHERE id = ? AND user_id = ?
                FOR UPDATE
                """,
                questId, userId
        );
        if (rows.isEmpty()) {
            throw new BusinessException(HttpStatus.NOT_FOUND, ErrorCodeEnum.RECIPIENT_NOT_FOUND, "Quest tidak ditemukan.");
        }

        Map<String, Object> q = rows.getFirst();
        String status = String.valueOf(q.get("STATUS"));
        if ("CLAIMED".equals(status)) {
            throw new BusinessException(ErrorCodeEnum.DUPLICATE_TRANSACTION, "Hadiah quest ini sudah pernah diklaim.");
        }
        if ("OFFERED".equals(status)) {
            throw new BusinessException(HttpStatus.UNPROCESSABLE_CONTENT, ErrorCodeEnum.VALIDATION_ERROR,
                    "Terima quest terlebih dahulu sebelum mengklaim hadiah.");
        }

        String questType = String.valueOf(q.get("QUEST_TYPE"));
        if ("SPEND_CAP".equals(questType)) {
            long limit = toLong(q.get("TARGET_LIMIT"));
            long spend = toLong(q.get("CURRENT_SPEND"));
            if (spend > limit) {
                throw new BusinessException(HttpStatus.UNPROCESSABLE_CONTENT, ErrorCodeEnum.VALIDATION_ERROR,
                        "Pengeluaran sudah melebihi batas hemat quest ini.");
            }
        } else {
            int targetCount = toInt(q.get("TARGET_COUNT"));
            int currentCount = toInt(q.get("CURRENT_COUNT"));
            if (currentCount < targetCount) {
                throw new BusinessException(HttpStatus.UNPROCESSABLE_CONTENT, ErrorCodeEnum.VALIDATION_ERROR,
                        "Progres aktivitas belum mencapai target (" + currentCount + "/" + targetCount + ").");
            }
        }

        OffsetDateTime now = WibTimeUtil.nowWib();
        jdbcTemplate.update(
                "UPDATE USER_QUESTS SET status = 'CLAIMED', claimed_at = ? WHERE id = ? AND user_id = ?",
                Timestamp.from(now.toInstant()), questId, userId
        );

        int xpGain = QUEST_CLAIM_XP;
        String rewardBadgeCode = q.get("REWARD_BADGE_CODE") != null ? String.valueOf(q.get("REWARD_BADGE_CODE")) : null;
        if (rewardBadgeCode != null && !rewardBadgeCode.isBlank()) {
            int unlockedNow = jdbcTemplate.update(
                    """
                    UPDATE USER_BADGES
                    SET progress_current = progress_target,
                        is_unlocked = 1,
                        unlocked_at = ?
                    WHERE user_id = ? AND badge_code = ? AND is_unlocked = 0
                    """,
                    Timestamp.from(now.toInstant()), userId, rewardBadgeCode
            );
            if (unlockedNow > 0) {
                xpGain += BADGE_UNLOCK_XP;
            }
        }

        awardHealthyXp(userId, xpGain);

        try {
            jdbcTemplate.update(
                    """
                    INSERT INTO USER_VOUCHERS (id, user_id, source_quest_id, title, merchant_scope, discount_amount, status, expires_at)
                    VALUES (?, ?, ?, ?, ?, ?, 'AVAILABLE', ?)
                    """,
                    "vch_" + CryptoHashUtil.newUuid().substring(0, 8),
                    userId,
                    questId,
                    String.valueOf(q.get("REWARD_VOUCHER_TITLE")),
                    "Tenant Partner BNI & QRIS",
                    toLong(q.get("REWARD_DISCOUNT_AMOUNT")),
                    Timestamp.from(now.plusDays(30).toInstant())
            );
        } catch (DuplicateKeyException ex) {
            throw new BusinessException(ErrorCodeEnum.DUPLICATE_TRANSACTION, "Voucher quest sudah pernah diterbitkan.");
        }

        return getRewardsWallet(userId);
    }

    @Transactional
    public VoucherItemDto redeemVoucher(String userId, String voucherId) {
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                "SELECT id, status FROM USER_VOUCHERS WHERE id = ? AND user_id = ? FOR UPDATE",
                voucherId, userId
        );
        if (rows.isEmpty()) {
            throw new BusinessException(HttpStatus.NOT_FOUND, ErrorCodeEnum.RECIPIENT_NOT_FOUND, "Voucher tidak ditemukan.");
        }
        String status = String.valueOf(rows.getFirst().get("STATUS"));
        if ("USED".equals(status)) {
            throw new BusinessException(ErrorCodeEnum.DUPLICATE_TRANSACTION, "Voucher ini sudah pernah digunakan.");
        }
        jdbcTemplate.update(
                "UPDATE USER_VOUCHERS SET status = 'USED', used_at = ? WHERE id = ? AND user_id = ?",
                Timestamp.from(WibTimeUtil.nowWib().toInstant()), voucherId, userId
        );
        return loadVouchers(userId).stream()
                .filter(v -> v.id().equals(voucherId))
                .findFirst()
                .orElseThrow();
    }

    @Transactional
    public RewardsWalletDataDto updatePinnedBadges(String userId, List<String> pinnedBadgeIds) {
        List<String> requested = pinnedBadgeIds == null ? List.of() : pinnedBadgeIds;
        if (requested.size() > 3) {
            throw new BusinessException(ErrorCodeEnum.VALIDATION_ERROR, "Maksimal hanya 3 badge yang dapat dipajang di Beranda.");
        }
        List<String> unlockedIds = jdbcTemplate.queryForList(
                "SELECT id FROM USER_BADGES WHERE user_id = ? AND is_unlocked = 1",
                String.class,
                userId
        );
        for (String id : requested) {
            if (!unlockedIds.contains(id)) {
                throw new BusinessException(ErrorCodeEnum.VALIDATION_ERROR,
                        "Hanya badge yang sudah terbuka milikmu yang boleh dipajang: " + id);
            }
        }
        String json = objectMapper.writeValueAsString(requested);
        jdbcTemplate.update(
                "UPDATE RPG_PROFILES SET pinned_badge_ids_json = ?, updated_at = ? WHERE user_id = ?",
                json, Timestamp.from(WibTimeUtil.nowWib().toInstant()), userId
        );
        return getRewardsWallet(userId);
    }

    private void awardHealthyXp(String userId, int xpDelta) {
        List<Map<String, Object>> profRows = jdbcTemplate.queryForList(
                "SELECT rpg_level, xp, next_level_xp FROM RPG_PROFILES WHERE user_id = ? FOR UPDATE",
                userId
        );
        if (profRows.isEmpty()) {
            return;
        }
        Map<String, Object> prof = profRows.getFirst();
        int level = toInt(prof.get("RPG_LEVEL"));
        int xp = toInt(prof.get("XP")) + xpDelta;
        int nextLevelXp = toInt(prof.get("NEXT_LEVEL_XP"));

        while (xp >= nextLevelXp) {
            xp -= nextLevelXp;
            level += 1;
            nextLevelXp += 150;
        }

        jdbcTemplate.update(
                "UPDATE RPG_PROFILES SET rpg_level = ?, xp = ?, next_level_xp = ?, updated_at = ? WHERE user_id = ?",
                level, xp, nextLevelXp, Timestamp.from(WibTimeUtil.nowWib().toInstant()), userId
        );
    }

    public List<QuestItemDto> loadQuests(String userId) {
        OffsetDateTime now = WibTimeUtil.nowWib();
        return jdbcTemplate.query(
                """
                SELECT q.id, q.quest_type, q.category_code, q.title, q.description,
                       q.target_limit, q.current_spend, q.target_count, q.current_count,
                       q.status, q.reward_badge_code, q.reward_voucher_title,
                       q.reward_discount_amount, q.expires_at,
                       COALESCE(b.title, 'Lencana Spesial') AS badge_title
                FROM USER_QUESTS q
                LEFT JOIN USER_BADGES b ON b.user_id = q.user_id AND b.badge_code = q.reward_badge_code
                WHERE q.user_id = ?
                ORDER BY q.created_at ASC
                """,
                (rs, rowNum) -> {
                    OffsetDateTime exp = rs.getObject("expires_at", OffsetDateTime.class);
                    int remDays = exp != null ? (int) Math.max(0, ChronoUnit.DAYS.between(now, exp)) : 0;
                    BigDecimal limit = rs.getBigDecimal("target_limit");
                    BigDecimal spend = rs.getBigDecimal("current_spend");
                    BigDecimal disc = rs.getBigDecimal("reward_discount_amount");
                    Integer tCount = rs.getObject("target_count") != null ? rs.getInt("target_count") : null;
                    Integer cCount = rs.getObject("current_count") != null ? rs.getInt("current_count") : 0;
                    return new QuestItemDto(
                            rs.getString("id"),
                            rs.getString("category_code"),
                            rs.getString("title"),
                            rs.getString("description") != null ? rs.getString("description") : rs.getString("title"),
                            limit != null ? limit.longValue() : 0L,
                            spend != null ? spend.longValue() : 0L,
                            remDays,
                            rs.getString("badge_title"),
                            rs.getString("reward_voucher_title"),
                            disc != null ? disc.longValue() : 0L,
                            rs.getString("status"),
                            rs.getString("quest_type"),
                            tCount,
                            cCount
                    );
                },
                userId
        );
    }

    private AssistantRpgProfileDto loadProfile(String userId) {
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                """
                SELECT rpg_level, xp, next_level_xp, streak_days, financial_class_code, pinned_badge_ids_json
                FROM RPG_PROFILES WHERE user_id = ?
                """,
                userId
        );
        if (rows.isEmpty()) {
            return new AssistantRpgProfileDto(1, 0, 200, 0, List.of(),
                    new FinancialClassDto("THE_STRATEGIST", "The Strategist",
                            "Aktif menjaga keseimbangan transaksi harian dan menyisihkan aset."));
        }
        Map<String, Object> row = rows.getFirst();
        List<String> pinned = List.of();
        Object pinnedRaw = row.get("PINNED_BADGE_IDS_JSON");
        if (pinnedRaw != null) {
            try {
                pinned = objectMapper.readValue(String.valueOf(pinnedRaw), new TypeReference<>() {});
            } catch (Exception ignored) {
                pinned = List.of();
            }
        }
        String classCode = String.valueOf(row.get("FINANCIAL_CLASS_CODE"));
        return new AssistantRpgProfileDto(
                toInt(row.get("RPG_LEVEL")),
                toInt(row.get("XP")),
                toInt(row.get("NEXT_LEVEL_XP")),
                toInt(row.get("STREAK_DAYS")),
                pinned,
                financialClassMeta(classCode)
        );
    }

    private List<BadgeItemDto> loadBadges(String userId) {
        return jdbcTemplate.query(
                """
                SELECT id, title, description, icon_key, tier, category,
                       progress_current, progress_target, is_unlocked, unlocked_at
                FROM USER_BADGES
                WHERE user_id = ?
                ORDER BY is_unlocked DESC, id ASC
                """,
                (rs, rowNum) -> {
                    OffsetDateTime unlockedAt = rs.getObject("unlocked_at", OffsetDateTime.class);
                    return new BadgeItemDto(
                            rs.getString("id"),
                            rs.getString("title"),
                            rs.getString("description") != null ? rs.getString("description") : "",
                            rs.getString("icon_key"),
                            rs.getString("tier"),
                            rs.getString("category"),
                            rs.getInt("progress_current"),
                            rs.getInt("progress_target"),
                            rs.getInt("is_unlocked") == 1,
                            unlockedAt != null ? WibTimeUtil.formatShortDate(unlockedAt) : null
                    );
                },
                userId
        );
    }

    private List<VoucherItemDto> loadVouchers(String userId) {
        return jdbcTemplate.query(
                """
                SELECT id, title, merchant_scope, discount_amount, status, expires_at
                FROM USER_VOUCHERS
                WHERE user_id = ?
                ORDER BY created_at DESC
                """,
                (rs, rowNum) -> {
                    OffsetDateTime exp = rs.getObject("expires_at", OffsetDateTime.class);
                    return new VoucherItemDto(
                            rs.getString("id"),
                            rs.getString("title"),
                            rs.getString("merchant_scope"),
                            rs.getBigDecimal("discount_amount").longValue(),
                            exp != null ? "Berlaku s.d. " + WibTimeUtil.formatShortDate(exp) : "Berlaku",
                            rs.getString("status")
                    );
                },
                userId
        );
    }

    private FinancialClassDto financialClassMeta(String code) {
        return switch (code) {
            case "THE_SAVER" -> new FinancialClassDto(code, "The Saver", "Konsisten menahan jajan harian dan menjaga batas hemat.");
            default -> new FinancialClassDto("THE_STRATEGIST", "The Strategist",
                    "Aktif menjaga keseimbangan transaksi harian dan menyisihkan aset Dana Pensiun.");
        };
    }

    private long toLong(Object val) {
        if (val == null) return 0L;
        return ((Number) val).longValue();
    }

    private int toInt(Object val) {
        if (val == null) return 0;
        return ((Number) val).intValue();
    }
}
