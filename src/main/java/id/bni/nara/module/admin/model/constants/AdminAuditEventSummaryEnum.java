package id.bni.nara.module.admin.model.constants;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/**
 * Human-readable Indonesian summaries for append-only security audit event types.
 */
@Getter
@RequiredArgsConstructor
public enum AdminAuditEventSummaryEnum {

    LOGIN_SUCCESS("Login berhasil"),
    LOGIN_FAILED("Login gagal"),
    LOGIN_BIOMETRIC("Login biometrik"),
    BIOMETRIC_ENROLLED("Biometrik perangkat didaftarkan"),
    PIN_VERIFIED("PIN terverifikasi"),
    PIN_FAILED("PIN salah"),
    PIN_LOCKED("PIN terkunci"),
    REFRESH_REPLAY_DETECTED("Pemakaian ulang refresh token terdeteksi"),
    PRIVACY_CONSENT_UPDATED("Izin privasi AI diperbarui"),
    AI_MEMORY_CLEARED("Memori asisten dihapus"),
    ADMIN_STATUS_UPDATED("Admin mengubah status pengguna"),
    ADMIN_BANK_CREATED("Admin menambah bank"),
    ADMIN_BANK_UPDATED("Admin mengubah bank"),
    ADMIN_TRANSFER_METHOD_UPDATED("Admin mengubah metode transfer"),
    ADMIN_EWALLET_CREATED("Admin menambah provider e-wallet"),
    ADMIN_EWALLET_UPDATED("Admin mengubah provider e-wallet"),
    ADMIN_BADGE_CREATED("Admin menambah badge"),
    ADMIN_BADGE_UPDATED("Admin mengubah badge"),
    ADMIN_QUEST_CREATED("Admin membuat quest"),
    ADMIN_QUEST_UPDATED("Admin mengubah quest"),
    ADMIN_QUEST_PUBLISHED("Admin menerbitkan quest");

    private final String summary;

    public static String resolveSummary(String eventType) {
        if (eventType == null || eventType.isBlank()) {
            return eventType;
        }
        try {
            return valueOf(eventType).summary;
        } catch (IllegalArgumentException ex) {
            return eventType;
        }
    }
}
