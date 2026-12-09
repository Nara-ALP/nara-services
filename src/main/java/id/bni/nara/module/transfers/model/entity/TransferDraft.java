package id.bni.nara.module.transfers.model.entity;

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

import java.math.BigDecimal;
import java.time.OffsetDateTime;

@Entity
@Table(name = "TRANSFER_DRAFTS")
@Getter
@Setter
@Builder
@EqualsAndHashCode(onlyExplicitlyIncluded = true)
@NoArgsConstructor
@AllArgsConstructor(access = AccessLevel.PRIVATE)
public class TransferDraft {

    @EqualsAndHashCode.Include
    @Id
    @Column(name = "id", nullable = false, length = 36)
    private String id;

    @Column(name = "token_hash", nullable = false, unique = true, length = 64)
    @NotBlank(message = "Token hash cannot be blank")
    private String tokenHash;

    @Column(name = "user_id", nullable = false, length = 36)
    @NotBlank(message = "User ID cannot be blank")
    private String userId;

    @Column(name = "intent_id", length = 36)
    private String intentId;

    @Column(name = "recipient_id", length = 36)
    private String recipientId;

    @Column(name = "source_account_id", length = 36)
    private String sourceAccountId;

    @Column(name = "dest_bank_code", nullable = false, length = 8)
    @NotBlank(message = "Destination bank code cannot be blank")
    private String destBankCode;

    @Column(name = "method_code", length = 20)
    private String methodCode;

    @Column(name = "dest_account_number", nullable = false, length = 32)
    @NotBlank(message = "Destination account number cannot be blank")
    private String destAccountNumber;

    @Column(name = "dest_account_holder_name", nullable = false, length = 140)
    @NotBlank(message = "Destination account holder name cannot be blank")
    private String destAccountHolderName;

    @Column(name = "switch_inquiry_ref", length = 64)
    private String switchInquiryRef;

    @Column(name = "amount", precision = 18, scale = 2)
    private BigDecimal amount;

    @Column(name = "fee_amount", precision = 18, scale = 2)
    private BigDecimal feeAmount;

    @Column(name = "expires_at", nullable = false)
    @NotNull(message = "Expires at cannot be null")
    private OffsetDateTime expiresAt;

    @Column(name = "cancelled_at")
    private OffsetDateTime cancelledAt;

    @Column(name = "created_at", nullable = false)
    private OffsetDateTime createdAt;
}
