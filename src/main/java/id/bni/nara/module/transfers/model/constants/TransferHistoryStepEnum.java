package id.bni.nara.module.transfers.model.constants;

import lombok.Getter;

@Getter
public enum TransferHistoryStepEnum {

    INITIATED(
            null,
            TransferStatusEnum.PROCESSING.name(),
            "Validasi PIN dan saldo dimulai",
            "TRANSFER_ENGINE"
    ),
    COMPLETED(
            TransferStatusEnum.PROCESSING.name(),
            TransferStatusEnum.SUCCESS.name(),
            "Dana berhasil didebit dan diteruskan",
            "TRANSFER_ENGINE"
    );

    private final String fromStatus;
    private final String toStatus;
    private final String detail;
    private final String changedBy;

    TransferHistoryStepEnum(String fromStatus, String toStatus, String detail, String changedBy) {
        this.fromStatus = fromStatus;
        this.toStatus = toStatus;
        this.detail = detail;
        this.changedBy = changedBy;
    }
}
