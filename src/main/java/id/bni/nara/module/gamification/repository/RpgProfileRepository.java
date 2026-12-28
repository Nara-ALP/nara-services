package id.bni.nara.module.gamification.repository;

import id.bni.nara.module.gamification.model.entity.RpgProfile;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

public interface RpgProfileRepository extends JpaRepository<RpgProfile, String> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT p FROM RpgProfile p WHERE p.userId = :userId")
    Optional<RpgProfile> findByUserIdForUpdate(@Param("userId") String userId);

    /** Distinct WIB days with a spending action (fees excluded), newest first; feeds the streak counter. */
    @Query(value = """
            SELECT DISTINCT TO_CHAR(created_at AT TIME ZONE 'Asia/Jakarta', 'YYYY-MM-DD') AS d
            FROM v_all_transactions
            WHERE user_id = :userId
              AND entry_type = 'DEBIT'
              AND category_code <> 'FEE'
              AND created_at >= :since
            ORDER BY d DESC
            """, nativeQuery = true)
    List<String> findActiveDaysWibSince(@Param("userId") String userId, @Param("since") OffsetDateTime since);
}
