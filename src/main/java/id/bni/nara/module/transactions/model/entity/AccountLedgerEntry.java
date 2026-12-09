package id.bni.nara.module.transactions.model.entity;

import id.bni.nara.module.transactions.model.constants.LedgerEntryStatusEnum;
import jakarta.persistence.*;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.Immutable;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

@Entity
@Immutable
@Table(name = "ACCOUNT_LEDGER_ENTRIES")
@Getter
@Setter
@Builder
@EqualsAndHashCode(onlyExplicitlyIncluded = true)
@NoArgsConstructor
@AllArgsConstructor(access = AccessLevel.PRIVATE)
public class AccountLedgerEntry {

    @EqualsAndHashCode.Include
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id", nullable = false)
    private Long id;

    @Column(name = "account_id", nullable = false, length = 36)
    @NotBlank(message = "Account ID cannot be blank")
    private String accountId;

    @Column(name = "transfer_id", length = 36)
    private String transferId;

    @Column(name = "ewallet_topup_id", length = 36)
    private String ewalletTopupId;

    @Column(name = "entry_type", nullable = false, length = 6)
    @NotBlank(message = "Entry type cannot be blank")
    private String entryType;

    @Column(name = "entry_code", nullable = false, length = 24)
    @NotBlank(message = "Entry code cannot be blank")
    private String entryCode;

    @Column(name = "category_code", nullable = false, length = 32)
    @NotBlank(message = "Category code cannot be blank")
    private String categoryCode;

    @Column(name = "merchant_name", length = 120)
    private String merchantName;

    @Column(name = "description", length = 200)
    private String description;

    @Column(name = "amount", nullable = false, precision = 18, scale = 2)
    @NotNull(message = "Amount cannot be null")
    private BigDecimal amount;

    @Column(name = "balance_after", nullable = false, precision = 18, scale = 2)
    @NotNull(message = "Balance after cannot be null")
    private BigDecimal balanceAfter;

    @Builder.Default
    @Column(name = "status", nullable = false, length = 12)
    @NotBlank(message = "Status cannot be blank")
    private String status = LedgerEntryStatusEnum.SUCCESS.name();

    @Column(name = "created_at", nullable = false)
    private OffsetDateTime createdAt;
}
