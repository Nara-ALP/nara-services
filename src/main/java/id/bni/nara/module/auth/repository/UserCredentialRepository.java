package id.bni.nara.module.auth.repository;

import id.bni.nara.module.auth.model.entity.UserCredential;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface UserCredentialRepository extends JpaRepository<UserCredential, String> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT c FROM UserCredential c WHERE c.userId = :userId")
    Optional<UserCredential> findByUserIdForUpdate(@Param("userId") String userId);

    Optional<UserCredential> findByBiometricTokenHash(String biometricTokenHash);
}
