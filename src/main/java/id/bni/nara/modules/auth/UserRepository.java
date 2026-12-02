package id.bni.nara.modules.auth;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface UserRepository extends JpaRepository<UserEntity, String> {

    @Query("SELECT u FROM UserEntity u WHERE LOWER(u.emailOrIdentifier) = LOWER(:identifier)")
    Optional<UserEntity> findByEmailOrIdentifierIgnoreCase(@Param("identifier") String identifier);
}
