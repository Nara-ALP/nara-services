package id.bni.nara.module.accounts.repository;

import id.bni.nara.module.accounts.model.entity.EwalletAccount;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface EwalletAccountRepository extends JpaRepository<EwalletAccount, String> {
    List<EwalletAccount> findByUserIdOrderByProviderCodeAsc(String userId);
    Optional<EwalletAccount> findByIdAndUserId(String id, String userId);
    List<EwalletAccount> findByUserIdAndProviderCodeIgnoreCase(String userId, String providerCode);
}
