package id.bni.nara.module.admin.service;

import id.bni.nara.common.util.CryptoHashUtil;
import id.bni.nara.common.util.WibTimeUtil;
import id.bni.nara.module.admin.model.dto.request.QuestUpsertRequest;
import id.bni.nara.module.admin.model.dto.response.QuestAdminDto;
import id.bni.nara.module.admin.model.dto.response.QuestPublishResultDto;
import id.bni.nara.module.admin.model.dto.response.QuestStatsDto;
import id.bni.nara.module.auth.service.SecurityEventService;
import id.bni.nara.module.gamification.model.entity.QuestTemplate;
import id.bni.nara.module.gamification.repository.BadgeDefinitionRepository;
import id.bni.nara.module.gamification.repository.QuestTemplateRepository;
import id.bni.nara.module.gamification.repository.UserBadgeRepository;
import id.bni.nara.module.gamification.repository.UserQuestRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import static id.bni.nara.module.admin.support.AdminSupport.*;

/**
 * Quest templates (QUEST_TEMPLATES) created by admins and published to customers as USER_QUESTS rows.
 */
@Service
public class AdminQuestService {

    /** Customer-side progress sync (UserQuestRepository) treats 'ALL' as the wildcard category. */
    private static final String FE_ALL_CATEGORY = "ALL_HEALTHY";
    private static final String DB_ALL_CATEGORY = "ALL";

    private static final long MIN_SPEND_LIMIT = 1_000L;
    private static final long MAX_SPEND_LIMIT = 100_000_000L;
    private static final int MAX_ACTION_COUNT = 100;

    private static final QuestStatsDto EMPTY_STATS = new QuestStatsDto(0, 0, 0);

    private final QuestTemplateRepository questTemplateRepository;
    private final BadgeDefinitionRepository badgeDefinitionRepository;
    private final UserQuestRepository userQuestRepository;
    private final UserBadgeRepository userBadgeRepository;
    private final SecurityEventService securityEventService;

    public AdminQuestService(
            QuestTemplateRepository questTemplateRepository,
            BadgeDefinitionRepository badgeDefinitionRepository,
            UserQuestRepository userQuestRepository,
            UserBadgeRepository userBadgeRepository,
            SecurityEventService securityEventService
    ) {
        this.questTemplateRepository = questTemplateRepository;
        this.badgeDefinitionRepository = badgeDefinitionRepository;
        this.userQuestRepository = userQuestRepository;
        this.userBadgeRepository = userBadgeRepository;
        this.securityEventService = securityEventService;
    }

    @Transactional(readOnly = true)
    public List<QuestAdminDto> listQuests() {
        Map<String, QuestStatsDto> stats = userQuestRepository.statsByTemplate().stream()
                .collect(Collectors.toMap(UserQuestRepository.TemplateStats::getTemplateId, AdminQuestService::toStats));
        return questTemplateRepository.findAllByOrderByCreatedAtDescCodeAsc().stream()
                .map(t -> toDto(t, stats.getOrDefault(t.getId(), EMPTY_STATS)))
                .toList();
    }

    @Transactional
    public QuestAdminDto createQuest(String adminId, QuestUpsertRequest req) {
        if (req.code() == null || req.code().isBlank()) {
            throw invalid("code", "Kode quest wajib diisi.");
        }
        if (questTemplateRepository.existsByCode(req.code())) {
            throw duplicate("code", req.code(), "Kode quest " + req.code() + " sudah terdaftar.");
        }
        validate(req);

        OffsetDateTime now = WibTimeUtil.nowWib();
        QuestTemplate template = new QuestTemplate();
        template.setId("qtpl_" + CryptoHashUtil.newUuid().replace("-", "").substring(0, 24));
        template.setCode(req.code());
        template.setCreatedBy(adminId);
        template.setCreatedAt(now);
        apply(template, req, now);
        QuestAdminDto created = toDto(questTemplateRepository.save(template), EMPTY_STATS);

        audit(adminId, "ADMIN_QUEST_CREATED",
                Map.of("questId", created.id(), "code", created.code(), "title", created.title()));
        return created;
    }

    @Transactional
    public QuestAdminDto updateQuest(String adminId, String questId, QuestUpsertRequest req) {
        QuestTemplate template = findTemplate(questId);
        validate(req);
        QuestStatsDto stats = statsOf(questId);
        QuestAdminDto before = toDto(template, stats);

        apply(template, req, WibTimeUtil.nowWib());
        QuestAdminDto after = toDto(questTemplateRepository.save(template), stats);

        Map<String, Object> changes = new LinkedHashMap<>();
        putChange(changes, "title", before.title(), after.title());
        putChange(changes, "description", before.description(), after.description());
        putChange(changes, "questType", before.questType(), after.questType());
        putChange(changes, "categoryCode", before.categoryCode(), after.categoryCode());
        putChange(changes, "targetLimit", before.targetLimit(), after.targetLimit());
        putChange(changes, "targetCount", before.targetCount(), after.targetCount());
        putChange(changes, "rewardBadgeCode", before.rewardBadgeCode(), after.rewardBadgeCode());
        putChange(changes, "rewardVoucherTitle", before.rewardVoucherTitle(), after.rewardVoucherTitle());
        putChange(changes, "rewardMerchantScope", before.rewardMerchantScope(), after.rewardMerchantScope());
        putChange(changes, "rewardDiscountAmount", before.rewardDiscountAmount(), after.rewardDiscountAmount());
        putChange(changes, "durationDays", before.durationDays(), after.durationDays());
        putChange(changes, "isActive", before.isActive(), after.isActive());
        audit(adminId, "ADMIN_QUEST_UPDATED", Map.of("questId", questId, "code", after.code(), "changes", changes));
        return after;
    }

    /**
     * Delivers the template as an OFFERED USER_QUESTS row to every ACTIVE customer who allows quest
     * personalization (missing consent row = default allowed). Customers that already received this template
     * are skipped, so publishing again only reaches new customers. If the quest rewards a badge, a locked
     * USER_BADGES row is ensured so the customer-side claim flow can unlock it.
     */
    @Transactional
    public QuestPublishResultDto publishQuest(String adminId, String questId) {
        QuestTemplate template = findTemplate(questId);
        if (!template.isActiveTemplate()) {
            throw invalid("isActive", "Quest nonaktif tidak dapat diterbitkan. Aktifkan quest terlebih dahulu.");
        }
        String badgeCode = template.getRewardBadgeCode();
        if (badgeCode != null && !badgeDefinitionRepository.existsByBadgeCodeAndIsActive(badgeCode, 1)) {
            throw invalid("rewardBadgeCode", "Badge reward " + badgeCode + " sedang nonaktif.");
        }

        int optOut = (int) userQuestRepository.countActiveCustomersOptedOutOfQuests();
        int alreadyReceived = (int) userQuestRepository.countEligibleCustomersAlreadyReceived(questId);

        String userQuestCategory = FE_ALL_CATEGORY.equals(template.getCategoryCode())
                ? DB_ALL_CATEGORY : template.getCategoryCode();
        int published = userQuestRepository.publishTemplateToEligibleCustomers(questId, userQuestCategory);
        if (badgeCode != null && published > 0) {
            userBadgeRepository.ensureLockedBadgeForTemplateRecipients(questId);
        }

        OffsetDateTime now = WibTimeUtil.nowWib();
        template.setPublishedAt(now);
        template.setUpdatedAt(now);
        questTemplateRepository.save(template);

        QuestPublishResultDto result = new QuestPublishResultDto(published, optOut, alreadyReceived);
        audit(adminId, "ADMIN_QUEST_PUBLISHED", Map.of(
                "questId", questId,
                "code", template.getCode(),
                "publishedCount", result.publishedCount(),
                "skippedOptOutCount", result.skippedOptOutCount(),
                "alreadyReceivedCount", result.alreadyReceivedCount()
        ));
        return result;
    }

    // ==================== helpers ====================

    private QuestTemplate findTemplate(String questId) {
        return questTemplateRepository.findById(questId)
                .orElseThrow(() -> notFound("Quest " + questId + " tidak ditemukan."));
    }

    private QuestStatsDto statsOf(String questId) {
        return userQuestRepository.statsForTemplate(questId).map(AdminQuestService::toStats).orElse(EMPTY_STATS);
    }

    private static void apply(QuestTemplate template, QuestUpsertRequest req, OffsetDateTime now) {
        boolean spendCap = "SPEND_CAP".equals(req.questType());
        template.setTitle(req.title().trim());
        template.setDescription(blankToNull(req.description()));
        template.setQuestType(req.questType());
        template.setCategoryCode(req.categoryCode());
        template.setTargetLimit(spendCap ? BigDecimal.valueOf(req.targetLimit()) : null);
        template.setTargetCount(spendCap ? null : req.targetCount());
        template.setRewardBadgeCode(blankToNull(req.rewardBadgeCode()));
        template.setRewardVoucherTitle(req.rewardVoucherTitle().trim());
        template.setRewardMerchantScope(blankToNull(req.rewardMerchantScope()));
        template.setRewardDiscountAmount(BigDecimal.valueOf(req.rewardDiscountAmount()));
        template.setDurationDays(req.durationDays());
        template.setIsActive(flag(req.isActive()));
        template.setUpdatedAt(now);
    }

    private void validate(QuestUpsertRequest req) {
        if ("SPEND_CAP".equals(req.questType())) {
            if (req.targetLimit() == null || req.targetLimit() < MIN_SPEND_LIMIT || req.targetLimit() > MAX_SPEND_LIMIT) {
                throw invalid("targetLimit", "Quest SPEND_CAP wajib punya targetLimit Rp1.000–Rp100.000.000.");
            }
            if (req.targetCount() != null) {
                throw invalid("targetCount", "Quest SPEND_CAP tidak memakai targetCount.");
            }
        } else {
            if (req.targetCount() == null || req.targetCount() < 1 || req.targetCount() > MAX_ACTION_COUNT) {
                throw invalid("targetCount", "Quest ACTION_COUNT wajib punya targetCount 1–100.");
            }
            if (req.targetLimit() != null) {
                throw invalid("targetLimit", "Quest ACTION_COUNT tidak memakai targetLimit.");
            }
        }
        String badge = blankToNull(req.rewardBadgeCode());
        if (badge != null && !badgeDefinitionRepository.existsByBadgeCodeAndIsActive(badge, 1)) {
            throw invalid("rewardBadgeCode", "Badge " + badge + " tidak ditemukan atau nonaktif.");
        }
    }

    private static QuestStatsDto toStats(UserQuestRepository.TemplateStats s) {
        return new QuestStatsDto(intOf(s.getOffered()), intOf(s.getActive()), intOf(s.getClaimed()));
    }

    private static int intOf(Number n) {
        return n != null ? n.intValue() : 0;
    }

    private static QuestAdminDto toDto(QuestTemplate t, QuestStatsDto stats) {
        return new QuestAdminDto(
                t.getId(),
                t.getCode(),
                t.getTitle(),
                t.getDescription(),
                t.getQuestType(),
                t.getCategoryCode(),
                moneyOrNull(t.getTargetLimit()),
                t.getTargetCount(),
                t.getRewardBadgeCode(),
                t.getRewardVoucherTitle(),
                t.getRewardMerchantScope(),
                moneyOrNull(t.getRewardDiscountAmount()),
                t.getDurationDays(),
                isOn(t.getIsActive()),
                iso(t.getPublishedAt()),
                stats,
                iso(t.getCreatedAt()),
                iso(t.getUpdatedAt())
        );
    }

    private void audit(String adminId, String eventType, Map<String, Object> extra) {
        securityEventService.recordSecurityEvent(adminId, eventType, auditDetail(adminId, extra));
    }
}
