package id.bni.nara.module.transfers.repository;

import id.bni.nara.module.transfers.model.entity.TransferMethod;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface TransferMethodRepository extends JpaRepository<TransferMethod, String> {

    List<TransferMethod> findAllByOrderByFeeAmountAscMethodCodeAsc();
}
