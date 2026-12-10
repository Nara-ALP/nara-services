package id.bni.nara.module.wrapped.model.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Lob;
import jakarta.persistence.Table;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.OffsetDateTime;

/** Cached wondr Wrapped payload for a closed (past) month; one row per user + period. */
@Entity
@Table(name = "WRAPPED_MONTHLY_SNAPSHOTS")
@Getter
@Setter
@EqualsAndHashCode(onlyExplicitlyIncluded = true)
@NoArgsConstructor
public class WrappedMonthlySnapshot {

    @EqualsAndHashCode.Include
    @Id
    @Column(name = "id", nullable = false, length = 36)
    private String id;

    @Column(name = "user_id", nullable = false, length = 36)
    private String userId;

    @Column(name = "period_ym", nullable = false, length = 7, columnDefinition = "CHAR(7)")
    private String periodYm;

    @Lob
    @Column(name = "payload_json", nullable = false)
    private String payloadJson;

    @Column(name = "generated_at", nullable = false)
    private OffsetDateTime generatedAt;
}
