package id.bni.nara.module.auth.model.entity;

import jakarta.persistence.*;
import jakarta.validation.constraints.NotBlank;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.OffsetDateTime;

@Entity
@Table(name = "USER_CREDENTIALS")
@Getter
@Setter
@EqualsAndHashCode(onlyExplicitlyIncluded = true)
@NoArgsConstructor
public class UserCredential {

    @EqualsAndHashCode.Include
    @Id
    @Column(name = "user_id", nullable = false, length = 36)
    private String userId;

    @Column(name = "pin_hash", nullable = false, length = 255)
    @NotBlank(message = "PIN hash cannot be blank")
    private String pinHash;

    @Column(name = "pin_hash_algo", nullable = false, length = 20)
    @NotBlank(message = "PIN hash algorithm cannot be blank")
    private String pinHashAlgo;

    @Column(name = "pin_failed_count", nullable = false)
    private Integer pinFailedCount = 0;

    @Column(name = "pin_locked_until")
    private OffsetDateTime pinLockedUntil;

    @Column(name = "biometric_token_hash", length = 64)
    private String biometricTokenHash;

    @Column(name = "pin_changed_at", nullable = false)
    private OffsetDateTime pinChangedAt;

    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt;
}
