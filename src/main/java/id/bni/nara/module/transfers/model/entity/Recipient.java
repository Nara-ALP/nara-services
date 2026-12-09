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

@Entity
@Table(name = "RECIPIENTS")
@Getter
@Setter
@Builder
@EqualsAndHashCode(onlyExplicitlyIncluded = true)
@NoArgsConstructor
@AllArgsConstructor(access = AccessLevel.PRIVATE)
public class Recipient {

    @EqualsAndHashCode.Include
    @Id
    @Column(name = "id", nullable = false, length = 36)
    private String id;

    @Column(name = "user_id", nullable = false, length = 36)
    @NotBlank(message = "User ID cannot be blank")
    private String userId;

    @Column(name = "bank_code", nullable = false, length = 8)
    @NotBlank(message = "Bank code cannot be blank")
    private String bankCode;

    @Column(name = "account_number", nullable = false, length = 32)
    @NotBlank(message = "Account number cannot be blank")
    private String accountNumber;

    @Column(name = "account_holder_name", nullable = false, length = 140)
    @NotBlank(message = "Account holder name cannot be blank")
    private String accountHolderName;

    @Column(name = "alias_name", length = 25)
    private String aliasName;

    @Builder.Default
    @Column(name = "is_saved", nullable = false)
    private Integer isSaved = 0;

    @Builder.Default
    @Column(name = "is_favorite", nullable = false)
    private Integer isFavorite = 0;

    @Column(name = "name_verified_at", nullable = false)
    private OffsetDateTime nameVerifiedAt;

    @Column(name = "last_transferred_at")
    private OffsetDateTime lastTransferredAt;

    @Column(name = "created_at", nullable = false)
    private OffsetDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt;

    @Column(name = "deleted_at")
    private OffsetDateTime deletedAt;

    public boolean isSavedRecipient() {
        return isSaved != null && isSaved == 1;
    }
}
