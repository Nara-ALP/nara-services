package id.bni.nara.module.transactions.model.constants;

import id.bni.nara.common.constants.ErrorCodeEnum;
import id.bni.nara.common.exception.error.BusinessException;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

import java.util.Map;

@Getter
@RequiredArgsConstructor
public enum TransactionErrorEnum {

    UNSUPPORTED_PERIOD_PRESET(ErrorCodeEnum.VALIDATION_ERROR, "Preset periode transaksi tidak didukung."),
    UNSUPPORTED_TRANSACTION_STATUS(ErrorCodeEnum.VALIDATION_ERROR, "Filter status transaksi tidak didukung."),
    INVALID_DATE_RANGE(ErrorCodeEnum.VALIDATION_ERROR, "Tanggal mulai tidak boleh melebihi tanggal akhir."),
    INVALID_PAGINATION(ErrorCodeEnum.VALIDATION_ERROR, "Parameter paginasi tidak valid.");

    private final ErrorCodeEnum errorCode;
    private final String message;

    public BusinessException toException() {
        return new BusinessException(errorCode, message);
    }

    public BusinessException toException(Map<String, Object> details) {
        return new BusinessException(errorCode, message, details);
    }
}
