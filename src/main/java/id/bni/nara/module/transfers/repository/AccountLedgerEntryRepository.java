package id.bni.nara.module.transfers.repository;

import id.bni.nara.module.transfers.model.entity.AccountLedgerEntry;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AccountLedgerEntryRepository extends JpaRepository<AccountLedgerEntry, Long> {
}
