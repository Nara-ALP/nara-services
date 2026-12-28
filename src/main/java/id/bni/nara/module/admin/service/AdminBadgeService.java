package id.bni.nara.module.admin.service;

import id.bni.nara.common.util.WibTimeUtil;
import id.bni.nara.module.admin.model.constants.AdminCatalogAuditEventEnum;
import id.bni.nara.module.admin.model.dto.request.BadgeCreateRequest;
import id.bni.nara.module.admin.model.dto.request.BadgeUpdateRequest;
import id.bni.nara.module.admin.model.dto.response.BadgeAdminDto;
import id.bni.nara.module.auth.service.SecurityEventService;
import id.bni.nara.module.gamification.model.entity.BadgeDefinition;
import id.bni.nara.module.gamification.repository.BadgeDefinitionRepository;
import id.bni.nara.module.gamification.repository.UserBadgeRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;

import static id.bni.nara.module.admin.support.AdminSupport.*;

/**
 * Focused master-data service for gamification badge definitions (extracted from AdminCatalogService per SRP).
 */
@Service
@RequiredArgsConstructor
public class AdminBadgeService {

    private static final int DEFAULT_XP_BONUS = 25;

    private final BadgeDefinitionRepository badgeDefinitionRepository;
    private final UserBadgeRepository userBadgeRepository;
    private final SecurityEventService securityEventService;

    @Transactional(readOnly = true)
    public List<BadgeAdminDto> listBadges(String tier, boolean includeInactive) {
        String tierFilter = tier != null && !tier.isBlank() ? tier.trim().toUpperCase(Locale.ROOT) : null;
        Map<String, Integer> unlocked = userBadgeRepository.countUnlockedByBadgeCode().stream()
                .collect(Collectors.toMap(
                        UserBadgeRepository.BadgeUnlockCount::getBadgeCode,
                        c -> c.getUnlockedCount().intValue()));
        return badgeDefinitionRepository.search(tierFilter, includeInactive).stream()
                .map(d -> toDto(d, unlocked.getOrDefault(d.getBadgeCode(), 0)))
                .toList();
    }

    @Transactional
    public BadgeAdminDto createBadge(String adminId, BadgeCreateRequest req) {
        if (badgeDefinitionRepository.existsByBadgeCodeIgnoreCase(req.badgeCode())) {
            throw duplicate("badgeCode", req.badgeCode(), "Kode badge " + req.badgeCode() + " sudah terdaftar.");
        }
        OffsetDateTime now = WibTimeUtil.nowWib();
        BadgeDefinition badge = new BadgeDefinition();
        badge.setBadgeCode(req.badgeCode());
        badge.setTitle(req.title().trim());
        badge.setDescription(blankToNull(req.description()));
        badge.setIconKey(req.iconKey());
        badge.setTier(req.tier());
        badge.setCategory(req.category());
        badge.setDefaultTarget(req.defaultTarget());
        badge.setXpBonus(req.xpBonus() != null ? req.xpBonus() : DEFAULT_XP_BONUS);
        badge.setIsActive(flag(req.isActive()));
        badge.setCreatedAt(now);
        badge.setUpdatedAt(now);
        BadgeAdminDto created = toDto(badgeDefinitionRepository.save(badge), 0);

        securityEventService.recordSecurityEvent(
                adminId,
                AdminCatalogAuditEventEnum.ADMIN_BADGE_CREATED.getEventCode(),
                auditDetail(adminId, Map.of("badgeCode", created.badgeCode(), "title", created.title()))
        );
        return created;
    }

    @Transactional
    public BadgeAdminDto updateBadge(String adminId, String badgeCode, BadgeUpdateRequest req) {
        BadgeDefinition badge = badgeDefinitionRepository.findById(badgeCode)
                .orElseThrow(() -> notFound("Badge " + badgeCode + " tidak ditemukan."));
        int unlockedCount = (int) userBadgeRepository.countByBadgeCodeAndIsUnlocked(badgeCode, 1);
        BadgeAdminDto before = toDto(badge, unlockedCount);

        badge.setTitle(req.title().trim());
        badge.setDescription(blankToNull(req.description()));
        badge.setIconKey(req.iconKey());
        badge.setTier(req.tier());
        badge.setCategory(req.category());
        badge.setDefaultTarget(req.defaultTarget());
        if (req.xpBonus() != null) {
            badge.setXpBonus(req.xpBonus());
        }
        badge.setIsActive(flag(req.isActive()));
        badge.setUpdatedAt(WibTimeUtil.nowWib());
        BadgeAdminDto after = toDto(badgeDefinitionRepository.save(badge), unlockedCount);

        userBadgeRepository.syncDisplayFields(badgeCode, badge.getTitle(), badge.getDescription(),
                badge.getIconKey(), badge.getTier(), badge.getCategory());

        Map<String, Object> changes = new LinkedHashMap<>();
        putChange(changes, "title", before.title(), after.title());
        putChange(changes, "description", before.description(), after.description());
        putChange(changes, "iconKey", before.iconKey(), after.iconKey());
        putChange(changes, "tier", before.tier(), after.tier());
        putChange(changes, "category", before.category(), after.category());
        putChange(changes, "defaultTarget", before.defaultTarget(), after.defaultTarget());
        putChange(changes, "xpBonus", before.xpBonus(), after.xpBonus());
        putChange(changes, "isActive", before.isActive(), after.isActive());
        securityEventService.recordSecurityEvent(
                adminId,
                AdminCatalogAuditEventEnum.ADMIN_BADGE_UPDATED.getEventCode(),
                auditDetail(adminId, Map.of("badgeCode", badgeCode, "changes", changes))
        );
        return after;
    }

    private static BadgeAdminDto toDto(BadgeDefinition badge, int unlockedCount) {
        return new BadgeAdminDto(
                badge.getBadgeCode(),
                badge.getTitle(),
                badge.getDescription(),
                badge.getIconKey(),
                badge.getTier(),
                badge.getCategory(),
                badge.getDefaultTarget(),
                badge.getXpBonus(),
                isOn(badge.getIsActive()),
                unlockedCount,
                iso(badge.getCreatedAt()),
                iso(badge.getUpdatedAt())
        );
    }
}
