package id.bni.nara.module.transfers.repository;

import id.bni.nara.module.transfers.model.entity.TransferMethod;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface TransferMethodRepository extends JpaRepository<TransferMethod, String> {

    List<TransferMethod> findByIsActiveOrderByFeeAmountAsc(Integer isActive);

    Optional<TransferMethod> findByMethodCodeAndIsActive(String methodCode, Integer isActive);
    List<TransferMethod> findAllByOrderByFeeAmountAscMethodCodeAsc();
}
