package id.bni.nara.module.admin.service;

import id.bni.nara.common.util.WibTimeUtil;
import id.bni.nara.module.accounts.model.entity.EwalletProvider;
import id.bni.nara.module.accounts.repository.EwalletAccountRepository;
import id.bni.nara.module.accounts.repository.EwalletProviderRepository;
import id.bni.nara.module.admin.model.constants.AdminCatalogAuditEventEnum;
import id.bni.nara.module.admin.model.dto.request.EwalletProviderCreateRequest;
import id.bni.nara.module.admin.model.dto.request.EwalletProviderUpdateRequest;
import id.bni.nara.module.admin.model.dto.response.EwalletProviderAdminDto;
import id.bni.nara.module.auth.service.SecurityEventService;
import lombok.RequiredArgsConstructor;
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
 * Focused master-data service for e-wallet providers and aliases (extracted from AdminCatalogService per SRP).
 */
@Service
@RequiredArgsConstructor
public class AdminEwalletProviderService {

    private static final int MAX_ALIASES_CSV_LENGTH = 400;

    private final EwalletProviderRepository ewalletProviderRepository;
    private final EwalletAccountRepository ewalletAccountRepository;
    private final SecurityEventService securityEventService;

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

        securityEventService.recordSecurityEvent(
                adminId,
                AdminCatalogAuditEventEnum.ADMIN_EWALLET_CREATED.getEventCode(),
                auditDetail(adminId, Map.of("providerCode", created.providerCode(), "providerName", created.providerName()))
        );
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
        securityEventService.recordSecurityEvent(
                adminId,
                AdminCatalogAuditEventEnum.ADMIN_EWALLET_UPDATED.getEventCode(),
                auditDetail(adminId, Map.of("providerCode", providerCode, "changes", changes))
        );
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
        if (joined.length() > MAX_ALIASES_CSV_LENGTH) {
            throw invalid("aliasesCsv", "Total panjang alias maksimal " + MAX_ALIASES_CSV_LENGTH + " karakter.");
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
}
