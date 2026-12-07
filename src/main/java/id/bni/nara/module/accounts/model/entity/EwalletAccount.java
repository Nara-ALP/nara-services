package id.bni.nara.module.accounts.model.entity;

import jakarta.persistence.*;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

@Entity
@Table(name = "EWALLET_ACCOUNTS", uniqueConstraints = {
        @UniqueConstraint(columnNames = {"user_id", "provider_code", "phone_number"})
})
@Getter
@Setter
@EqualsAndHashCode(onlyExplicitlyIncluded = true)
@NoArgsConstructor
public class EwalletAccount {

    @EqualsAndHashCode.Include
    @Id
    @Column(name = "id", nullable = false, length = 36)
    private String id;

    @Column(name = "user_id", nullable = false, length = 36)
    @NotBlank(message = "User ID cannot be blank")
    private String userId;

    @Column(name = "provider_code", nullable = false, length = 20)
    @NotBlank(message = "Provider code cannot be blank")
    private String providerCode;

    @Column(name = "provider_name", nullable = false, length = 40)
    @NotBlank(message = "Provider name cannot be blank")
    private String providerName;

    @Column(name = "phone_number", nullable = false, length = 20)
    @NotBlank(message = "Phone number cannot be blank")
    private String phoneNumber;

    @Column(name = "label_hint", length = 40)
    private String labelHint;

    @Column(name = "is_linked", nullable = false)
    private Integer isLinked = 1;

    @Column(name = "cached_balance", nullable = false, precision = 18, scale = 2)
    @NotNull(message = "Cached balance cannot be null")
    private BigDecimal cachedBalance = BigDecimal.ZERO;

    @Column(name = "last_topped_up_at")
    private OffsetDateTime lastToppedUpAt;

    @Column(name = "created_at", nullable = false)
    private OffsetDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt;

    public boolean isLinkedAccount() {
        return isLinked != null && isLinked == 1;
    }
}
