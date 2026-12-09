package id.bni.nara.module.transfers.repository;

import id.bni.nara.module.transfers.model.entity.Bank;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface BankRepository extends JpaRepository<Bank, String> {

    List<Bank> findByIsActiveOrderByIsHomeBankDescBankNameAsc(Integer isActive);

    Optional<Bank> findByBankCodeAndIsActive(String bankCode, Integer isActive);

    Optional<Bank> findFirstByIsHomeBankAndIsActive(Integer isHomeBank, Integer isActive);
}
