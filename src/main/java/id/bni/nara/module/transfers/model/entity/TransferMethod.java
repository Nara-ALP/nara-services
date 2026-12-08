package id.bni.nara.module.transfers.model.entity;

import jakarta.persistence.*;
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
@EqualsAndHashCode(onlyExplicitlyIncluded = true)
@NoArgsConstructor
public class TransferMethod {

    @EqualsAndHashCode.Include
    @Id
    @Column(name = "method_code", nullable = false, length = 20)
    private String methodCode;

    @Column(name = "method_name", nullable = false, length = 60)
    private String methodName;

    @Column(name = "fee_amount", nullable = false, precision = 18, scale = 2)
    private BigDecimal feeAmount;

    @Column(name = "min_amount", nullable = false, precision = 18, scale = 2)
    private BigDecimal minAmount;

    @Column(name = "max_amount", nullable = false, precision = 18, scale = 2)
    private BigDecimal maxAmount;

    @Column(name = "is_active", nullable = false)
    private Integer isActive = 1;

    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt;
}
