package id.bni.nara.modules.accounts;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface AccountRepository extends JpaRepository<AccountEntity, String> {

    List<AccountEntity> findByUserIdOrderByIsPrimaryDescAccountNumberAsc(String userId);

    Optional<AccountEntity> findByIdAndUserId(String id, String userId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT a FROM AccountEntity a WHERE a.id = :id AND a.userId = :userId")
    Optional<AccountEntity> findByIdAndUserIdForUpdate(@Param("id") String id, @Param("userId") String userId);
}
