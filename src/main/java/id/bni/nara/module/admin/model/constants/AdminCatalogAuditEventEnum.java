package id.bni.nara.module.admin.model.constants;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/**
 * Security audit event codes emitted by Admin master-data catalog services.
 */
@Getter
@RequiredArgsConstructor
public enum AdminCatalogAuditEventEnum {

    ADMIN_BANK_CREATED("ADMIN_BANK_CREATED"),
    ADMIN_BANK_UPDATED("ADMIN_BANK_UPDATED"),
    ADMIN_TRANSFER_METHOD_UPDATED("ADMIN_TRANSFER_METHOD_UPDATED"),
    ADMIN_EWALLET_CREATED("ADMIN_EWALLET_CREATED"),
    ADMIN_EWALLET_UPDATED("ADMIN_EWALLET_UPDATED"),
    ADMIN_BADGE_CREATED("ADMIN_BADGE_CREATED"),
    ADMIN_BADGE_UPDATED("ADMIN_BADGE_UPDATED");

    private final String eventCode;
}
