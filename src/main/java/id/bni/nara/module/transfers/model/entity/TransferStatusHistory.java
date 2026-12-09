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
import org.hibernate.annotations.Immutable;

import java.time.OffsetDateTime;

@Entity
@Immutable
@Table(name = "TRANSFER_STATUS_HISTORY")
@Getter
@Setter
@Builder
@EqualsAndHashCode(onlyExplicitlyIncluded = true)
@NoArgsConstructor
@AllArgsConstructor(access = AccessLevel.PRIVATE)
public class TransferStatusHistory {

    @EqualsAndHashCode.Include
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id", nullable = false)
    private Long id;

    @Column(name = "transfer_id", nullable = false, length = 36)
    @NotBlank(message = "Transfer ID cannot be blank")
    private String transferId;

    @Column(name = "from_status", length = 12)
    private String fromStatus;

    @Column(name = "to_status", nullable = false, length = 12)
    @NotBlank(message = "To status cannot be blank")
    private String toStatus;

    @Column(name = "reason_code", length = 30)
    private String reasonCode;

    @Column(name = "detail", length = 400)
    private String detail;

    @Column(name = "changed_by", nullable = false, length = 40)
    @NotBlank(message = "Changed by cannot be blank")
    private String changedBy;

    @Column(name = "created_at", nullable = false)
    private OffsetDateTime createdAt;
}
