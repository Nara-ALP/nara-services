package id.bni.nara.module.accounts.repository;

import id.bni.nara.module.accounts.model.entity.EwalletAccount;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.Optional;

public interface EwalletAccountRepository extends JpaRepository<EwalletAccount, String> {
    List<EwalletAccount> findByUserIdOrderByProviderCodeAsc(String userId);
    Optional<EwalletAccount> findByIdAndUserId(String id, String userId);
    List<EwalletAccount> findByUserIdAndProviderCodeIgnoreCase(String userId, String providerCode);

    /** Linked customer accounts per provider (Web Admin e-wallet list). */
    @Query("SELECT a.providerCode AS providerCode, COUNT(a) AS linkedCount FROM EwalletAccount a WHERE a.isLinked = 1 GROUP BY a.providerCode")
    List<ProviderLinkCount> countLinkedByProvider();

    long countByProviderCodeAndIsLinked(String providerCode, Integer isLinked);

    interface ProviderLinkCount {
        String getProviderCode();

        Number getLinkedCount();
    }
}
