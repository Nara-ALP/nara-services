package id.bni.nara.module.privacy.model.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.OffsetDateTime;

/** UU PDP consent flags for AI data processing. A customer without a row is treated as fully consenting. */
@Entity
@Table(name = "USER_PRIVACY_CONSENTS")
@Getter
@Setter
@EqualsAndHashCode(onlyExplicitlyIncluded = true)
@NoArgsConstructor
public class UserPrivacyConsent {

    public static final String DEFAULT_CONSENT_VERSION = "UU-PDP-v1.0";

    @EqualsAndHashCode.Include
    @Id
    @Column(name = "user_id", nullable = false, length = 36)
    private String userId;

    @Column(name = "allow_anomaly_analysis", nullable = false)
    private Integer allowAnomalyAnalysis = 1;

    @Column(name = "allow_wrapped_analytics", nullable = false)
    private Integer allowWrappedAnalytics = 1;

    @Column(name = "allow_quest_personalization", nullable = false)
    private Integer allowQuestPersonalization = 1;

    @Column(name = "consent_version", nullable = false, length = 20)
    private String consentVersion = DEFAULT_CONSENT_VERSION;

    @Column(name = "memory_cleared_at")
    private OffsetDateTime memoryClearedAt;

    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt;

    public UserPrivacyConsent(String userId) {
        this.userId = userId;
    }

    public boolean isAnomalyAllowed() {
        return isOn(allowAnomalyAnalysis);
    }

    public boolean isWrappedAllowed() {
        return isOn(allowWrappedAnalytics);
    }

    public boolean isQuestAllowed() {
        return isOn(allowQuestPersonalization);
    }

    private static boolean isOn(Integer flag) {
        return flag != null && flag == 1;
    }
}
