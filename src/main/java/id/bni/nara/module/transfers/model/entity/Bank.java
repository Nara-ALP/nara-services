package id.bni.nara.module.transfers.model.entity;

import jakarta.persistence.*;
import jakarta.validation.constraints.NotBlank;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.OffsetDateTime;

/**
 * Destination bank master. Used by the Web Admin for CRUD; TransfersService keeps reading BANKS via JdbcTemplate.
 */
@Entity
@Table(name = "BANKS")
@Getter
@Setter
@Builder
@EqualsAndHashCode(onlyExplicitlyIncluded = true)
@NoArgsConstructor
@AllArgsConstructor(access = AccessLevel.PRIVATE)
public class Bank {

    @EqualsAndHashCode.Include
    @Id
    @Column(name = "bank_code", nullable = false, length = 8)
    private String bankCode;

    @Column(name = "bank_name", nullable = false, length = 100)
    @NotBlank(message = "Bank name cannot be blank")
    private String bankName;

    @Column(name = "short_name", nullable = false, length = 40)
    @NotBlank(message = "Short name cannot be blank")
    private String shortName;

    @Column(name = "bic_code", length = 11)
    private String bicCode;

    @Builder.Default
    @Column(name = "is_home_bank", nullable = false)
    private Integer isHomeBank = 0;

    @Builder.Default
    @Column(name = "supports_bi_fast", nullable = false)
    private Integer supportsBiFast = 1;

    @Builder.Default
    @Column(name = "supports_online", nullable = false)
    private Integer supportsOnline = 1;

    @Builder.Default
    @Column(name = "is_active", nullable = false)
    private Integer isActive = 1;

    @Column(name = "created_at", nullable = false)
    private OffsetDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt;

    public boolean isHomeBankFlag() {
        return isHomeBank != null && isHomeBank == 1;
    }

    public boolean supportsBiFastTransfer() {
        return supportsBiFast != null && supportsBiFast == 1;
    }
}
