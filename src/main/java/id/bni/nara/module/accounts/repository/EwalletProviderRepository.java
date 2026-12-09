package id.bni.nara.module.accounts.repository;

import id.bni.nara.module.accounts.model.entity.EwalletProvider;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface EwalletProviderRepository extends JpaRepository<EwalletProvider, String> {

    List<EwalletProvider> findAllByOrderByProviderNameAsc();

    /** Other providers, used to keep NLU aliases unique across providers. */
    List<EwalletProvider> findByProviderCodeNot(String providerCode);

    long countByIsActive(Integer isActive);
}
