package id.bni.nara.module.transfers.repository;

import id.bni.nara.module.transfers.model.entity.TransferStatusHistory;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TransferStatusHistoryRepository extends JpaRepository<TransferStatusHistory, Long> {
}
