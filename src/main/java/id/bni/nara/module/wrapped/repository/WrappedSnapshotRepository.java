package id.bni.nara.module.wrapped.repository;

import id.bni.nara.module.wrapped.model.entity.WrappedMonthlySnapshot;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface WrappedSnapshotRepository extends JpaRepository<WrappedMonthlySnapshot, String> {

    Optional<WrappedMonthlySnapshot> findByUserIdAndPeriodYm(String userId, String periodYm);

    /**
     * Inserts the snapshot only if none exists for the user + period (unique uq_wrapped_user_period).
     * MERGE keeps concurrent first-time requests from failing on the unique constraint.
     */
    @Modifying
    @Query(value = """
            MERGE INTO WRAPPED_MONTHLY_SNAPSHOTS t
            USING (SELECT :userId AS user_id, :periodYm AS period_ym FROM DUAL) s
            ON (t.user_id = s.user_id AND t.period_ym = s.period_ym)
            WHEN NOT MATCHED THEN
                INSERT (id, user_id, period_ym, payload_json)
                VALUES (:id, :userId, :periodYm, :payloadJson)
            """, nativeQuery = true)
    int insertIfAbsent(
            @Param("id") String id,
            @Param("userId") String userId,
            @Param("periodYm") String periodYm,
            @Param("payloadJson") String payloadJson
    );
}
