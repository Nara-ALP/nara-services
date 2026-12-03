package id.bni.nara.module.accounts.model.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

@Entity
@Table(name = "EWALLET_ACCOUNTS")
public class EwalletAccount {

    @Id
    @Column(name = "id", length = 36, nullable = false)
    private String id;

    @Column(name = "user_id", length = 36, nullable = false)
    private String userId;

    @Column(name = "provider_code", length = 20, nullable = false)
    private String providerCode;

    @Column(name = "provider_name", length = 40, nullable = false)
    private String providerName;

    @Column(name = "phone_number", length = 20, nullable = false)
    private String phoneNumber;

    @Column(name = "label_hint", length = 40)
    private String labelHint;

    @Column(name = "is_linked", nullable = false)
    private Integer isLinked;

    @Column(name = "cached_balance", precision = 18, scale = 2, nullable = false)
    private BigDecimal cachedBalance;

    @Column(name = "last_topped_up_at")
    private OffsetDateTime lastToppedUpAt;

    @Column(name = "created_at", nullable = false)
    private OffsetDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt;

    public String getId() { return id; }
    public String getUserId() { return userId; }
    public String getProviderCode() { return providerCode; }
    public String getProviderName() { return providerName; }
    public String getPhoneNumber() { return phoneNumber; }
    public String getLabelHint() { return labelHint; }
    public boolean isLinkedAccount() { return isLinked != null && isLinked == 1; }
    public BigDecimal getCachedBalance() { return cachedBalance; }
    public void setCachedBalance(BigDecimal cachedBalance) { this.cachedBalance = cachedBalance; }
    public void setLastToppedUpAt(OffsetDateTime lastToppedUpAt) { this.lastToppedUpAt = lastToppedUpAt; }
    public void setUpdatedAt(OffsetDateTime updatedAt) { this.updatedAt = updatedAt; }
}
