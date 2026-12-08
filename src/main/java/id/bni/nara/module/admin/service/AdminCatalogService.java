package id.bni.nara.module.admin.service;

import id.bni.nara.common.util.WibTimeUtil;
import id.bni.nara.module.accounts.model.entity.EwalletProvider;
import id.bni.nara.module.accounts.repository.EwalletAccountRepository;
import id.bni.nara.module.accounts.repository.EwalletProviderRepository;
import id.bni.nara.module.admin.model.dto.request.BadgeCreateRequest;
import id.bni.nara.module.admin.model.dto.request.BadgeUpdateRequest;
import id.bni.nara.module.admin.model.dto.request.BankCreateRequest;
import id.bni.nara.module.admin.model.dto.request.BankUpdateRequest;
import id.bni.nara.module.admin.model.dto.request.EwalletProviderCreateRequest;
import id.bni.nara.module.admin.model.dto.request.EwalletProviderUpdateRequest;
import id.bni.nara.module.admin.model.dto.request.TransferMethodUpdateRequest;
import id.bni.nara.module.admin.model.dto.response.BadgeAdminDto;
import id.bni.nara.module.admin.model.dto.response.BankAdminDto;
import id.bni.nara.module.admin.model.dto.response.EwalletProviderAdminDto;
import id.bni.nara.module.admin.model.dto.response.TransferMethodAdminDto;
import id.bni.nara.module.auth.service.SecurityEventService;
import id.bni.nara.module.gamification.model.entity.BadgeDefinition;
import id.bni.nara.module.gamification.repository.BadgeDefinitionRepository;
import id.bni.nara.module.gamification.repository.UserBadgeRepository;
import id.bni.nara.module.transfers.model.entity.Bank;
import id.bni.nara.module.transfers.model.entity.TransferMethod;
import id.bni.nara.module.transfers.repository.BankRepository;
import id.bni.nara.module.transfers.repository.TransferMethodRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import static id.bni.nara.module.admin.support.AdminSupport.*;

/**
 * Master-data management for the Web Admin portal: banks, transfer methods, e-wallet providers, badges.
 * Codes are immutable after creation and nothing is hard-deleted (deactivate via isActive instead).
 */
@Service
public class AdminCatalogService {

    private static final int DEFAULT_XP_BONUS = 25;

    private final BankRepository bankRepository;
    private final TransferMethodRepository transferMethodRepository;
    private final EwalletProviderRepository ewalletProviderRepository;
    private final EwalletAccountRepository ewalletAccountRepository;
    private final BadgeDefinitionRepository badgeDefinitionRepository;
    private final UserBadgeRepository userBadgeRepository;
    private final SecurityEventService securityEventService;

    public AdminCatalogService(
            BankRepository bankRepository,
            TransferMethodRepository transferMethodRepository,
            EwalletProviderRepository ewalletProviderRepository,
            EwalletAccountRepository ewalletAccountRepository,
            BadgeDefinitionRepository badgeDefinitionRepository,
            UserBadgeRepository userBadgeRepository,
            SecurityEventService securityEventService
    ) {
        this.bankRepository = bankRepository;
        this.transferMethodRepository = transferMethodRepository;
        this.ewalletProviderRepository = ewalletProviderRepository;
        this.ewalletAccountRepository = ewalletAccountRepository;
        this.badgeDefinitionRepository = badgeDefinitionRepository;
        this.userBadgeRepository = userBadgeRepository;
        this.securityEventService = securityEventService;
    }

    // ==================== BANKS ====================

    @Transactional(readOnly = true)
    public List<BankAdminDto> listBanks(String q, Boolean isActive) {
        String like = q != null && !q.isBlank() ? "%" + q.trim().toUpperCase(Locale.ROOT) + "%" : null;
        return bankRepository.search(like, isActive != null ? flag(isActive) : null).stream()
                .map(AdminCatalogService::toDto)
                .toList();
    }

    @Transactional
    public BankAdminDto createBank(String adminId, BankCreateRequest req) {
        if (bankRepository.existsById(req.bankCode())) {
            throw duplicate("bankCode", req.bankCode(), "Kode bank " + req.bankCode() + " sudah terdaftar.");
        }
        OffsetDateTime now = WibTimeUtil.nowWib();
        Bank bank = new Bank();
        bank.setBankCode(req.bankCode());
        bank.setBankName(req.bankName().trim());
        bank.setShortName(req.shortName().trim());
        bank.setBicCode(blankToNull(req.bicCode()));
        bank.setIsHomeBank(0);
        bank.setSupportsBiFast(flag(req.supportsBiFast()));
        bank.setSupportsOnline(flag(req.supportsOnline()));
        bank.setIsActive(flag(req.isActive()));
        bank.setCreatedAt(now);
        bank.setUpdatedAt(now);
        BankAdminDto created = toDto(bankRepository.save(bank));

        audit(adminId, "ADMIN_BANK_CREATED", Map.of("bankCode", created.bankCode(), "bankName", created.bankName()));
        return created;
    }

    @Transactional
    public BankAdminDto updateBank(String adminId, String bankCode, BankUpdateRequest req) {
        Bank bank = bankRepository.findById(bankCode)
                .orElseThrow(() -> notFound("Bank " + bankCode + " tidak ditemukan."));
        if (bank.isHomeBankFlag() && !req.isActive()) {
            throw invalid("isActive", "Bank home (" + bankCode + ") tidak boleh dinonaktifkan.");
        }
        BankAdminDto before = toDto(bank);

        bank.setBankName(req.bankName().trim());
        bank.setShortName(req.shortName().trim());
        bank.setBicCode(blankToNull(req.bicCode()));
        bank.setSupportsBiFast(flag(req.supportsBiFast()));
        bank.setSupportsOnline(flag(req.supportsOnline()));
        bank.setIsActive(flag(req.isActive()));
        bank.setUpdatedAt(WibTimeUtil.nowWib());
        BankAdminDto after = toDto(bankRepository.save(bank));

        Map<String, Object> changes = new LinkedHashMap<>();
        putChange(changes, "bankName", before.bankName(), after.bankName());
        putChange(changes, "shortName", before.shortName(), after.shortName());
        putChange(changes, "bicCode", before.bicCode(), after.bicCode());
        putChange(changes, "supportsBiFast", before.supportsBiFast(), after.supportsBiFast());
        putChange(changes, "supportsOnline", before.supportsOnline(), after.supportsOnline());
        putChange(changes, "isActive", before.isActive(), after.isActive());
        audit(adminId, "ADMIN_BANK_UPDATED", Map.of("bankCode", bankCode, "changes", changes));
        return after;
    }

    private static BankAdminDto toDto(Bank bank) {
        return new BankAdminDto(
                bank.getBankCode(),
                bank.getBankName(),
                bank.getShortName(),
                bank.getBicCode(),
                isOn(bank.getSupportsBiFast()),
                isOn(bank.getSupportsOnline()),
                isOn(bank.getIsActive()),
                isOn(bank.getIsHomeBank()),
                iso(bank.getCreatedAt()),
                iso(bank.getUpdatedAt())
        );
    }

    // ==================== TRANSFER METHODS ====================

    @Transactional(readOnly = true)
    public List<TransferMethodAdminDto> listTransferMethods() {
        return transferMethodRepository.findAllByOrderByFeeAmountAscMethodCodeAsc().stream()
                .map(AdminCatalogService::toDto)
                .toList();
    }

    @Transactional
    public TransferMethodAdminDto updateTransferMethod(String adminId, String methodCode, TransferMethodUpdateRequest req) {
        TransferMethod method = transferMethodRepository.findById(methodCode)
                .orElseThrow(() -> notFound("Metode transfer " + methodCode + " tidak ditemukan."));
        if (req.minAmount() >= req.maxAmount()) {
            throw invalid("minAmount", "Nominal minimum harus lebih kecil dari nominal maksimum.");
        }
        TransferMethodAdminDto before = toDto(method);

        method.setFeeAmount(BigDecimal.valueOf(req.feeAmount()));
        method.setMinAmount(BigDecimal.valueOf(req.minAmount()));
        method.setMaxAmount(BigDecimal.valueOf(req.maxAmount()));
        method.setIsActive(flag(req.isActive()));
        method.setUpdatedAt(WibTimeUtil.nowWib());
        TransferMethodAdminDto after = toDto(transferMethodRepository.save(method));

        Map<String, Object> changes = new LinkedHashMap<>();
        putChange(changes, "feeAmount", before.feeAmount(), after.feeAmount());
        putChange(changes, "minAmount", before.minAmount(), after.minAmount());
        putChange(changes, "maxAmount", before.maxAmount(), after.maxAmount());
        putChange(changes, "isActive", before.isActive(), after.isActive());
        audit(adminId, "ADMIN_TRANSFER_METHOD_UPDATED", Map.of("methodCode", methodCode, "changes", changes));
        return after;
    }

    private static TransferMethodAdminDto toDto(TransferMethod method) {
        return new TransferMethodAdminDto(
                method.getMethodCode(),
                method.getMethodName(),
                money(method.getFeeAmount()),
                money(method.getMinAmount()),
                money(method.getMaxAmount()),
                isOn(method.getIsActive()),
                iso(method.getUpdatedAt())
        );
    }

    // ==================== E-WALLET PROVIDERS ====================

    @Transactional(readOnly = true)
    public List<EwalletProviderAdminDto> listEwalletProviders() {
        Map<String, Integer> linked = ewalletAccountRepository.countLinkedByProvider().stream()
                .collect(Collectors.toMap(
                        EwalletAccountRepository.ProviderLinkCount::getProviderCode,
                        c -> c.getLinkedCount().intValue()));
        return ewalletProviderRepository.findAllByOrderByProviderNameAsc().stream()
                .map(p -> toDto(p, linked.getOrDefault(p.getProviderCode(), 0)))
                .toList();
    }

    @Transactional
    public EwalletProviderAdminDto createEwalletProvider(String adminId, EwalletProviderCreateRequest req) {
        if (ewalletProviderRepository.existsById(req.providerCode())) {
            throw duplicate("providerCode", req.providerCode(), "Kode provider " + req.providerCode() + " sudah terdaftar.");
        }
        validateTopupRange(req.minTopupAmount(), req.maxTopupAmount());
        String aliases = normalizeAliases(req.aliasesCsv());
        ensureAliasesAvailable(aliases, req.providerCode());

        OffsetDateTime now = WibTimeUtil.nowWib();
        EwalletProvider provider = new EwalletProvider();
        provider.setProviderCode(req.providerCode());
        provider.setProviderName(req.providerName().trim());
        provider.setAdminFee(BigDecimal.valueOf(req.adminFee()));
        provider.setMinTopupAmount(BigDecimal.valueOf(req.minTopupAmount()));
        provider.setMaxTopupAmount(BigDecimal.valueOf(req.maxTopupAmount()));
        provider.setAliasesCsv(aliases);
        provider.setBrandColor(req.brandColor().toUpperCase(Locale.ROOT));
        provider.setIsActive(flag(req.isActive()));
        provider.setCreatedAt(now);
        provider.setUpdatedAt(now);
        EwalletProviderAdminDto created = toDto(ewalletProviderRepository.save(provider), 0);

        audit(adminId, "ADMIN_EWALLET_CREATED",
                Map.of("providerCode", created.providerCode(), "providerName", created.providerName()));
        return created;
    }

    @Transactional
    public EwalletProviderAdminDto updateEwalletProvider(String adminId, String providerCode, EwalletProviderUpdateRequest req) {
        EwalletProvider provider = ewalletProviderRepository.findById(providerCode)
                .orElseThrow(() -> notFound("Provider e-wallet " + providerCode + " tidak ditemukan."));
        validateTopupRange(req.minTopupAmount(), req.maxTopupAmount());
        String aliases = normalizeAliases(req.aliasesCsv());
        ensureAliasesAvailable(aliases, providerCode);

        int linkedCount = (int) ewalletAccountRepository.countByProviderCodeAndIsLinked(providerCode, 1);
        EwalletProviderAdminDto before = toDto(provider, linkedCount);

        provider.setProviderName(req.providerName().trim());
        provider.setAdminFee(BigDecimal.valueOf(req.adminFee()));
        provider.setMinTopupAmount(BigDecimal.valueOf(req.minTopupAmount()));
        provider.setMaxTopupAmount(BigDecimal.valueOf(req.maxTopupAmount()));
        provider.setAliasesCsv(aliases);
        provider.setBrandColor(req.brandColor().toUpperCase(Locale.ROOT));
        provider.setIsActive(flag(req.isActive()));
        provider.setUpdatedAt(WibTimeUtil.nowWib());
        EwalletProviderAdminDto after = toDto(ewalletProviderRepository.save(provider), linkedCount);

        Map<String, Object> changes = new LinkedHashMap<>();
        putChange(changes, "providerName", before.providerName(), after.providerName());
        putChange(changes, "adminFee", before.adminFee(), after.adminFee());
        putChange(changes, "minTopupAmount", before.minTopupAmount(), after.minTopupAmount());
        putChange(changes, "maxTopupAmount", before.maxTopupAmount(), after.maxTopupAmount());
        putChange(changes, "aliasesCsv", before.aliasesCsv(), after.aliasesCsv());
        putChange(changes, "brandColor", before.brandColor(), after.brandColor());
        putChange(changes, "isActive", before.isActive(), after.isActive());
        audit(adminId, "ADMIN_EWALLET_UPDATED", Map.of("providerCode", providerCode, "changes", changes));
        return after;
    }

    private static EwalletProviderAdminDto toDto(EwalletProvider provider, int linkedAccountCount) {
        return new EwalletProviderAdminDto(
                provider.getProviderCode(),
                provider.getProviderName(),
                money(provider.getAdminFee()),
                money(provider.getMinTopupAmount()),
                money(provider.getMaxTopupAmount()),
                provider.getAliasesCsv(),
                provider.getBrandColor(),
                isOn(provider.getIsActive()),
                linkedAccountCount,
                iso(provider.getCreatedAt()),
                iso(provider.getUpdatedAt())
        );
    }

    private static void validateTopupRange(long min, long max) {
        if (min >= max) {
            throw invalid("minTopupAmount", "Nominal top-up minimum harus lebih kecil dari maksimum.");
        }
    }

    static String normalizeAliases(String aliasesCsv) {
        Set<String> aliases = new LinkedHashSet<>();
        Arrays.stream(aliasesCsv.split(","))
                .map(a -> a.trim().toLowerCase(Locale.ROOT))
                .filter(a -> !a.isEmpty())
                .forEach(aliases::add);
        if (aliases.isEmpty()) {
            throw invalid("aliasesCsv", "Minimal satu alias wajib diisi.");
        }
        String joined = String.join(",", aliases);
        if (joined.length() > 400) {
            throw invalid("aliasesCsv", "Total panjang alias maksimal 400 karakter.");
        }
        return joined;
    }

    private void ensureAliasesAvailable(String aliases, String ownProviderCode) {
        List<EwalletProvider> others = ewalletProviderRepository.findByProviderCodeNot(ownProviderCode);
        for (String alias : aliases.split(",")) {
            for (EwalletProvider other : others) {
                if (Arrays.asList(other.getAliasesCsv().split(",")).contains(alias)) {
                    throw duplicate("aliasesCsv", alias,
                            "Alias '" + alias + "' sudah dipakai provider " + other.getProviderCode() + ".");
                }
            }
        }
    }

    // ==================== BADGES ====================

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

        audit(adminId, "ADMIN_BADGE_CREATED", Map.of("badgeCode", created.badgeCode(), "title", created.title()));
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

        // Keep the customer-facing copies (USER_BADGES is denormalized) in sync; progress is untouched.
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
        audit(adminId, "ADMIN_BADGE_UPDATED", Map.of("badgeCode", badgeCode, "changes", changes));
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

    // ==================== HELPERS ====================

    private void audit(String adminId, String eventType, Map<String, Object> extra) {
        securityEventService.recordSecurityEvent(adminId, eventType, auditDetail(adminId, extra));
    }
}
