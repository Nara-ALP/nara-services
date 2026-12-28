package id.bni.nara.module.admin.service;

import id.bni.nara.common.util.WibTimeUtil;
import id.bni.nara.module.admin.model.constants.AdminCatalogAuditEventEnum;
import id.bni.nara.module.admin.model.dto.request.BankCreateRequest;
import id.bni.nara.module.admin.model.dto.request.BankUpdateRequest;
import id.bni.nara.module.admin.model.dto.response.BankAdminDto;
import id.bni.nara.module.auth.service.SecurityEventService;
import id.bni.nara.module.transfers.model.entity.Bank;
import id.bni.nara.module.transfers.repository.BankRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import static id.bni.nara.module.admin.support.AdminSupport.*;

/**
 * Focused master-data service for destination banks (extracted from AdminCatalogService per SRP).
 */
@Service
@RequiredArgsConstructor
public class AdminBankService {

    private final BankRepository bankRepository;
    private final SecurityEventService securityEventService;

    @Transactional(readOnly = true)
    public List<BankAdminDto> listBanks(String q, Boolean isActive) {
        String like = q != null && !q.isBlank() ? "%" + q.trim().toUpperCase(Locale.ROOT) + "%" : null;
        return bankRepository.search(like, isActive != null ? flag(isActive) : null).stream()
                .map(AdminBankService::toDto)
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

        securityEventService.recordSecurityEvent(
                adminId,
                AdminCatalogAuditEventEnum.ADMIN_BANK_CREATED.getEventCode(),
                auditDetail(adminId, Map.of("bankCode", created.bankCode(), "bankName", created.bankName()))
        );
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
        securityEventService.recordSecurityEvent(
                adminId,
                AdminCatalogAuditEventEnum.ADMIN_BANK_UPDATED.getEventCode(),
                auditDetail(adminId, Map.of("bankCode", bankCode, "changes", changes))
        );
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
}
