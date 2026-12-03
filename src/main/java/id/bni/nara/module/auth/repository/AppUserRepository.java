package id.bni.nara.module.auth.repository;

import id.bni.nara.module.auth.model.entity.AppUser;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface AppUserRepository extends JpaRepository<AppUser, String> {

    @Query("SELECT u FROM AppUser u WHERE LOWER(u.emailOrIdentifier) = LOWER(:identifier)")
    Optional<AppUser> findByEmailOrIdentifierIgnoreCase(@Param("identifier") String identifier);
}
