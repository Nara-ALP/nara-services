package id.bni.nara.module.accounts.model.entity;

import id.bni.nara.common.constants.CurrencyCodeEnum;
import id.bni.nara.module.accounts.model.constants.AccountErrorEnum;
import id.bni.nara.module.accounts.model.constants.AccountStatusEnum;
import id.bni.nara.module.accounts.model.constants.CardThemeEnum;
import jakarta.persistence.*;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.AccessLevel;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

@Entity
@Table(name = "ACCOUNTS")
@Getter
@Setter
@EqualsAndHashCode(onlyExplicitlyIncluded = true)
@NoArgsConstructor
public class Account {

    @EqualsAndHashCode.Include
    @Id
    @Column(name = "id", nullable = false, length = 36)
    private String id;

    @Column(name = "user_id", nullable = false, length = 36)
    @NotBlank(message = "User ID cannot be blank")
    private String userId;

    @Column(name = "account_number", nullable = false, unique = true, length = 32)
    @NotBlank(message = "Account number cannot be blank")
    private String accountNumber;

    @Column(name = "product_name", nullable = false, length = 80)
    @NotBlank(message = "Product name cannot be blank")
    private String productName;

    @Column(name = "currency", nullable = false, length = 3, columnDefinition = "CHAR(3)")
    @NotBlank(message = "Currency cannot be blank")
    private String currency = CurrencyCodeEnum.IDR.name();

    @Column(name = "status", nullable = false, length = 16)
    @NotBlank(message = "Status cannot be blank")
    private String status = AccountStatusEnum.ACTIVE.name();

    @Column(name = "is_primary", nullable = false)
    private Integer isPrimary = 0;

    @Column(name = "card_theme", nullable = false, length = 16)
    @NotBlank(message = "Card theme cannot be blank")
    private String cardTheme = CardThemeEnum.ORANGE.getTheme();

    @Setter(AccessLevel.NONE)
    @Column(name = "effective_balance", nullable = false, precision = 18, scale = 2)
    @NotNull(message = "Effective balance cannot be null")
    private BigDecimal effectiveBalance = BigDecimal.ZERO;

    @Column(name = "daily_transfer_limit", nullable = false, precision = 18, scale = 2)
    @NotNull(message = "Daily transfer limit cannot be null")
    private BigDecimal dailyTransferLimit = BigDecimal.valueOf(100_000_000L);

    @Version
    @Column(name = "version", nullable = false)
    private Long version = 0L;

    @Column(name = "created_at", nullable = false)
    private OffsetDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt;

    public boolean isPrimaryAccount() {
        return isPrimary != null && isPrimary == 1;
    }

    public boolean isActiveAccount() {
        return AccountStatusEnum.ACTIVE.name().equals(this.status);
    }

    public void initializeBalance(BigDecimal initialBalance) {
        if (initialBalance == null || initialBalance.compareTo(BigDecimal.ZERO) < 0) {
            throw AccountErrorEnum.INVALID_INITIAL_BALANCE.toException();
        }
        this.effectiveBalance = initialBalance;
    }

    public BigDecimal debit(BigDecimal amount, OffsetDateTime timestamp) {
        if (amount == null || amount.compareTo(BigDecimal.ZERO) <= 0) {
            throw AccountErrorEnum.INVALID_DEBIT_AMOUNT.toException();
        }
        if (this.effectiveBalance.compareTo(amount) < 0) {
            throw AccountErrorEnum.INSUFFICIENT_EFFECTIVE_BALANCE.toException();
        }
        this.effectiveBalance = this.effectiveBalance.subtract(amount);
        this.updatedAt = timestamp;
        return this.effectiveBalance;
    }

    public BigDecimal credit(BigDecimal amount, OffsetDateTime timestamp) {
        if (amount == null || amount.compareTo(BigDecimal.ZERO) <= 0) {
            throw AccountErrorEnum.INVALID_CREDIT_AMOUNT.toException();
        }
        this.effectiveBalance = this.effectiveBalance.add(amount);
        this.updatedAt = timestamp;
        return this.effectiveBalance;
    }
}
