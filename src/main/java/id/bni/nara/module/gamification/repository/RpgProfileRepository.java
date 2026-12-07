package id.bni.nara.module.gamification.repository;

import id.bni.nara.module.gamification.model.entity.RpgProfile;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface RpgProfileRepository extends JpaRepository<RpgProfile, String> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT p FROM RpgProfile p WHERE p.userId = :userId")
    Optional<RpgProfile> findByUserIdForUpdate(@Param("userId") String userId);
}
