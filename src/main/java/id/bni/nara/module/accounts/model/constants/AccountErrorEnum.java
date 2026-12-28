package id.bni.nara.module.accounts.model.constants;

import id.bni.nara.common.constants.ErrorCodeEnum;
import id.bni.nara.common.exception.error.BusinessException;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

@Getter
@RequiredArgsConstructor
public enum AccountErrorEnum {

    INVALID_DEBIT_AMOUNT(ErrorCodeEnum.VALIDATION_ERROR, "Nominal debit rekening harus lebih besar dari nol."),
    INVALID_CREDIT_AMOUNT(ErrorCodeEnum.VALIDATION_ERROR, "Nominal kredit rekening harus lebih besar dari nol."),
    INVALID_INITIAL_BALANCE(ErrorCodeEnum.VALIDATION_ERROR, "Saldo awal rekening tidak boleh bernilai negatif."),
    INSUFFICIENT_EFFECTIVE_BALANCE(ErrorCodeEnum.INSUFFICIENT_BALANCE, "Saldo efektif rekening tidak mencukupi.");

    private final ErrorCodeEnum errorCode;
    private final String message;

    public BusinessException toException() {
        return new BusinessException(errorCode, message);
    }
}
