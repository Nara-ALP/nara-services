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

/** Transfer method (fee & limits). Used by the Web Admin; TransfersService keeps its JdbcTemplate reads. */
@Entity
@Table(name = "TRANSFER_METHODS")
@Getter
@Setter
@Builder
@EqualsAndHashCode(onlyExplicitlyIncluded = true)
@NoArgsConstructor
@AllArgsConstructor(access = AccessLevel.PRIVATE)
public class TransferMethod {

    @EqualsAndHashCode.Include
    @Id
    @Column(name = "method_code", nullable = false, length = 20)
    private String methodCode;

    @Column(name = "method_name", nullable = false, length = 60)
    @NotBlank(message = "Method name cannot be blank")
    private String methodName;

    @Column(name = "fee_amount", nullable = false, precision = 18, scale = 2)
    @NotNull(message = "Fee amount cannot be null")
    private BigDecimal feeAmount;

    @Builder.Default
    @Column(name = "min_amount", nullable = false, precision = 18, scale = 2)
    @NotNull(message = "Min amount cannot be null")
    private BigDecimal minAmount = BigDecimal.valueOf(10_000L);

    @Builder.Default
    @Column(name = "max_amount", nullable = false, precision = 18, scale = 2)
    @NotNull(message = "Max amount cannot be null")
    private BigDecimal maxAmount = BigDecimal.valueOf(250_000_000L);

    @Builder.Default
    @Column(name = "is_active", nullable = false)
    private Integer isActive = 1;

    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt;
}
