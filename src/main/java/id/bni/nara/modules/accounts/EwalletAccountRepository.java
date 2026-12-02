package id.bni.nara.modules.accounts;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface EwalletAccountRepository extends JpaRepository<EwalletAccountEntity, String> {
    List<EwalletAccountEntity> findByUserIdOrderByProviderCodeAsc(String userId);
    Optional<EwalletAccountEntity> findByIdAndUserId(String id, String userId);
    List<EwalletAccountEntity> findByUserIdAndProviderCodeIgnoreCase(String userId, String providerCode);
}
