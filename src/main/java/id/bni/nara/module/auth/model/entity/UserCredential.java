package id.bni.nara.module.auth.model.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.OffsetDateTime;

@Entity
@Table(name = "USER_CREDENTIALS")
public class UserCredential {

    @Id
    @Column(name = "user_id", length = 36, nullable = false)
    private String userId;

    @Column(name = "pin_hash", length = 255, nullable = false)
    private String pinHash;

    @Column(name = "pin_hash_algo", length = 20, nullable = false)
    private String pinHashAlgo;

    @Column(name = "pin_failed_count", nullable = false)
    private Integer pinFailedCount = 0;

    @Column(name = "pin_locked_until")
    private OffsetDateTime pinLockedUntil;

    @Column(name = "biometric_token_hash", length = 64)
    private String biometricTokenHash;

    @Column(name = "pin_changed_at", nullable = false)
    private OffsetDateTime pinChangedAt;

    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt;

    public String getUserId() { return userId; }
    public String getPinHash() { return pinHash; }
    public String getPinHashAlgo() { return pinHashAlgo; }
    public Integer getPinFailedCount() { return pinFailedCount; }
    public void setPinFailedCount(Integer pinFailedCount) { this.pinFailedCount = pinFailedCount; }
    public OffsetDateTime getPinLockedUntil() { return pinLockedUntil; }
    public void setPinLockedUntil(OffsetDateTime pinLockedUntil) { this.pinLockedUntil = pinLockedUntil; }
    public String getBiometricTokenHash() { return biometricTokenHash; }
    public void setBiometricTokenHash(String biometricTokenHash) { this.biometricTokenHash = biometricTokenHash; }
    public OffsetDateTime getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(OffsetDateTime updatedAt) { this.updatedAt = updatedAt; }
}
