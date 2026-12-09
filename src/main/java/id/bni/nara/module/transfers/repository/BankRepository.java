package id.bni.nara.module.transfers.repository;

import id.bni.nara.module.transfers.model.entity.Bank;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface BankRepository extends JpaRepository<Bank, String> {

    List<Bank> findByIsActiveOrderByIsHomeBankDescBankNameAsc(Integer isActive);
    /** {@code q} must already be upper-cased and wrapped in '%'; null parameters disable the filter. */
    @Query("""
            SELECT b FROM Bank b
            WHERE (:q IS NULL OR UPPER(b.bankCode) LIKE :q OR UPPER(b.shortName) LIKE :q OR UPPER(b.bankName) LIKE :q)
              AND (:isActive IS NULL OR b.isActive = :isActive)
            ORDER BY b.isHomeBank DESC, b.bankCode ASC
            """)
    List<Bank> search(@Param("q") String q, @Param("isActive") Integer isActive);

    Optional<Bank> findByBankCodeAndIsActive(String bankCode, Integer isActive);

    Optional<Bank> findFirstByIsHomeBankAndIsActive(Integer isHomeBank, Integer isActive);
    long countByIsActive(Integer isActive);
}
