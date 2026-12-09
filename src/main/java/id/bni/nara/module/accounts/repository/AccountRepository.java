package id.bni.nara.module.accounts.repository;

import id.bni.nara.module.accounts.model.entity.Account;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface AccountRepository extends JpaRepository<Account, String> {

    List<Account> findByUserIdOrderByIsPrimaryDescAccountNumberAsc(String userId);

    List<Account> findByUserIdAndStatusOrderByIsPrimaryDescAccountNumberAsc(String userId, String status);

    Optional<Account> findByAccountNumberAndStatus(String accountNumber, String status);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT a FROM Account a WHERE a.id = :id AND a.userId = :userId")
    Optional<Account> findByIdAndUserIdForUpdate(@Param("id") String id, @Param("userId") String userId);
}
