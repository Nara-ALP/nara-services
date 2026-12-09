package id.bni.nara.module.privacy.model.constants;

import lombok.Getter;

import java.util.Arrays;
import java.util.List;

/** SECURITY_EVENTS event types shown in the customer's AI Privacy Vault audit trail. */
@Getter
public enum PrivacyAuditEventEnum {

    PRIVACY_CONSENT_UPDATED("Preferensi persetujuan data AI (UU-PDP) diperbarui"),
    AI_MEMORY_CLEARED("Memori percakapan Sahabat Wondr dibersihkan");

    private final String actionLabel;

    PrivacyAuditEventEnum(String actionLabel) {
        this.actionLabel = actionLabel;
    }

    public static List<String> eventTypes() {
        return Arrays.stream(values()).map(Enum::name).toList();
    }

    /** Unknown types fall back to the consent label, as before. */
    public static PrivacyAuditEventEnum from(String eventType) {
        return AI_MEMORY_CLEARED.name().equals(eventType) ? AI_MEMORY_CLEARED : PRIVACY_CONSENT_UPDATED;
    }
}
