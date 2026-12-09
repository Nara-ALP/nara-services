package id.bni.nara.module.gamification.repository;

import id.bni.nara.module.gamification.model.entity.UserVoucher;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface UserVoucherRepository extends JpaRepository<UserVoucher, String> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT v FROM UserVoucher v WHERE v.id = :id AND v.userId = :userId")
    Optional<UserVoucher> findByIdAndUserIdForUpdate(@Param("id") String id, @Param("userId") String userId);

    List<UserVoucher> findByUserIdOrderByCreatedAtDesc(String userId);
}
