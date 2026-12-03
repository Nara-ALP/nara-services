package id.bni.nara.module.accounts.model.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

@Entity
@Table(name = "ACCOUNTS")
public class Account {

    @Id
    @Column(name = "id", length = 36, nullable = false)
    private String id;

    @Column(name = "user_id", length = 36, nullable = false)
    private String userId;

    @Column(name = "account_number", length = 32, nullable = false)
    private String accountNumber;

    @Column(name = "product_name", length = 80, nullable = false)
    private String productName;

    @Column(name = "currency", columnDefinition = "CHAR(3)", length = 3, nullable = false)
    private String currency;

    @Column(name = "status", length = 16, nullable = false)
    private String status;

    @Column(name = "is_primary", nullable = false)
    private Integer isPrimary;

    @Column(name = "card_theme", length = 16, nullable = false)
    private String cardTheme;

    @Column(name = "effective_balance", precision = 18, scale = 2, nullable = false)
    private BigDecimal effectiveBalance;

    @Column(name = "daily_transfer_limit", precision = 18, scale = 2, nullable = false)
    private BigDecimal dailyTransferLimit;

    @Version
    @Column(name = "version", nullable = false)
    private Long version;

    @Column(name = "created_at", nullable = false)
    private OffsetDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt;

    public String getId() { return id; }
    public String getUserId() { return userId; }
    public String getAccountNumber() { return accountNumber; }
    public String getProductName() { return productName; }
    public String getCurrency() { return currency; }
    public String getStatus() { return status; }
    public boolean isPrimaryAccount() { return isPrimary != null && isPrimary == 1; }
    public String getCardTheme() { return cardTheme; }
    public BigDecimal getEffectiveBalance() { return effectiveBalance; }
    public void setEffectiveBalance(BigDecimal effectiveBalance) { this.effectiveBalance = effectiveBalance; }
    public BigDecimal getDailyTransferLimit() { return dailyTransferLimit; }
    public OffsetDateTime getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(OffsetDateTime updatedAt) { this.updatedAt = updatedAt; }
}
