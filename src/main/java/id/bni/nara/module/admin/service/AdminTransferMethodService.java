package id.bni.nara.module.admin.service;

import id.bni.nara.common.util.WibTimeUtil;
import id.bni.nara.module.admin.model.constants.AdminCatalogAuditEventEnum;
import id.bni.nara.module.admin.model.dto.request.TransferMethodUpdateRequest;
import id.bni.nara.module.admin.model.dto.response.TransferMethodAdminDto;
import id.bni.nara.module.auth.service.SecurityEventService;
import id.bni.nara.module.transfers.model.entity.TransferMethod;
import id.bni.nara.module.transfers.repository.TransferMethodRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static id.bni.nara.module.admin.support.AdminSupport.*;

/**
 * Focused master-data service for transfer methods, fees, and limits (extracted from AdminCatalogService per SRP).
 */
@Service
@RequiredArgsConstructor
public class AdminTransferMethodService {

    private final TransferMethodRepository transferMethodRepository;
    private final SecurityEventService securityEventService;

    @Transactional(readOnly = true)
    public List<TransferMethodAdminDto> listTransferMethods() {
        return transferMethodRepository.findAllByOrderByFeeAmountAscMethodCodeAsc().stream()
                .map(AdminTransferMethodService::toDto)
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
        securityEventService.recordSecurityEvent(
                adminId,
                AdminCatalogAuditEventEnum.ADMIN_TRANSFER_METHOD_UPDATED.getEventCode(),
                auditDetail(adminId, Map.of("methodCode", methodCode, "changes", changes))
        );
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
}
