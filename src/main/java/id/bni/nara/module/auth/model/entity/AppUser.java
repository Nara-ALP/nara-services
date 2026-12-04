package id.bni.nara.module.auth.model.entity;

import id.bni.nara.module.auth.model.constants.UserRoleEnum;
import id.bni.nara.module.auth.model.constants.UserStatusEnum;
import jakarta.persistence.*;
import jakarta.validation.constraints.NotBlank;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.OffsetDateTime;

@Entity
@Table(name = "USERS")
@Getter
@Setter
@EqualsAndHashCode(onlyExplicitlyIncluded = true)
@NoArgsConstructor
public class AppUser {

    @EqualsAndHashCode.Include
    @Id
    @Column(name = "id", nullable = false, length = 36)
    private String id;

    @Column(name = "cif_number", nullable = false, unique = true, length = 20)
    @NotBlank(message = "CIF number cannot be blank")
    private String cifNumber;

    @Column(name = "email", nullable = false, unique = true, length = 120)
    @NotBlank(message = "Email cannot be blank")
    private String email;

    @Column(name = "full_name", nullable = false, length = 120)
    @NotBlank(message = "Full name cannot be blank")
    private String fullName;

    @Column(name = "display_name", length = 60)
    private String displayName;

    @Column(name = "poin_wondr", nullable = false)
    private Integer poinWondr = 0;

    @Column(name = "role", nullable = false, length = 20)
    private String role = UserRoleEnum.CUSTOMER.name();

    @Column(name = "status", nullable = false, length = 16)
    private String status = UserStatusEnum.ACTIVE.name();

    @Column(name = "created_at", nullable = false)
    private OffsetDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt;
}
