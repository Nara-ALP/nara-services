package id.bni.nara.module.accounts.model.entity;

import jakarta.persistence.*;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

/** Master e-wallet provider catalog (V6), managed from the Web Admin portal. */
@Entity
@Table(name = "EWALLET_PROVIDERS")
@Getter
@Setter
@EqualsAndHashCode(onlyExplicitlyIncluded = true)
@NoArgsConstructor
public class EwalletProvider {

    @EqualsAndHashCode.Include
    @Id
    @Column(name = "provider_code", nullable = false, length = 20)
    private String providerCode;

    @Column(name = "provider_name", nullable = false, length = 40)
    private String providerName;

    @Column(name = "admin_fee", nullable = false, precision = 18, scale = 2)
    private BigDecimal adminFee = BigDecimal.ZERO;

    @Column(name = "min_topup_amount", nullable = false, precision = 18, scale = 2)
    private BigDecimal minTopupAmount;

    @Column(name = "max_topup_amount", nullable = false, precision = 18, scale = 2)
    private BigDecimal maxTopupAmount;

    @Column(name = "aliases_csv", nullable = false, length = 400)
    private String aliasesCsv;

    @Column(name = "brand_color", nullable = false, length = 7)
    private String brandColor;

    @Column(name = "is_active", nullable = false)
    private Integer isActive = 1;

    @Column(name = "created_at", nullable = false)
    private OffsetDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt;

    public boolean isActiveProvider() {
        return isActive != null && isActive == 1;
    }
}
