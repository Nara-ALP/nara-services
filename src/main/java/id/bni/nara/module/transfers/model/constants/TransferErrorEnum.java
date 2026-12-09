package id.bni.nara.module.transfers.model.constants;

import id.bni.nara.common.constants.ErrorCodeEnum;
import id.bni.nara.common.exception.error.BusinessException;
import lombok.Getter;

import java.util.Map;

@Getter
public enum TransferErrorEnum {

    INVALID_DESTINATION_BANK(ErrorCodeEnum.VALIDATION_ERROR, "Bank tujuan tidak valid."),
    DESTINATION_BANK_NOT_FOUND(ErrorCodeEnum.RECIPIENT_NOT_FOUND, "Bank tujuan tidak ditemukan."),
    SAVED_RECIPIENT_LIMIT_REACHED(ErrorCodeEnum.VALIDATION_ERROR, "Batas maksimal 250 penerima tersimpan telah tercapai."),
    RECIPIENT_NOT_FOUND(ErrorCodeEnum.RECIPIENT_NOT_FOUND, "Penerima tidak ditemukan."),
    PROXY_VALUE_REQUIRED(ErrorCodeEnum.VALIDATION_ERROR, "Nomor HP atau email proxy BI-Fast wajib diisi."),
    PROXY_NOT_FOUND(ErrorCodeEnum.RECIPIENT_NOT_FOUND, "Proxy BI-Fast tidak ditemukan atau belum terdaftar."),
    ACCOUNT_DESTINATION_REQUIRED(ErrorCodeEnum.VALIDATION_ERROR, "Bank tujuan dan nomor rekening wajib diisi."),
    DESTINATION_ACCOUNT_NOT_FOUND(ErrorCodeEnum.RECIPIENT_NOT_FOUND, "Nomor rekening tujuan tidak ditemukan."),
    IDEMPOTENCY_KEY_REQUIRED(ErrorCodeEnum.VALIDATION_ERROR, "Header Idempotency-Key wajib disertakan."),
    IDEMPOTENCY_AMOUNT_MISMATCH(ErrorCodeEnum.DUPLICATE_TRANSACTION, "Idempotency-Key sudah digunakan untuk nominal transaksi berbeda."),
    INQUIRY_TOKEN_NOT_FOUND(ErrorCodeEnum.RECIPIENT_NOT_FOUND, "Token inquiry transfer tidak ditemukan."),
    INQUIRY_TOKEN_FORBIDDEN(ErrorCodeEnum.FORBIDDEN, "Token inquiry bukan milik pengguna ini."),
    DRAFT_ALREADY_USED(ErrorCodeEnum.DUPLICATE_TRANSACTION, "Draf transfer ini sudah pernah dieksekusi."),
    DRAFT_EXPIRED(ErrorCodeEnum.VALIDATION_ERROR, "Sesi konfirmasi transfer sudah kedaluwarsa. Ulangi inquiry."),
    DRAFT_AMOUNT_MISMATCH(ErrorCodeEnum.VALIDATION_ERROR, "Nominal transfer tidak sesuai dengan draf inquiry."),
    DRAFT_SOURCE_ACCOUNT_MISMATCH(ErrorCodeEnum.VALIDATION_ERROR, "Rekening sumber tidak sesuai dengan draf inquiry."),
    SOURCE_ACCOUNT_FORBIDDEN(ErrorCodeEnum.FORBIDDEN, "Rekening sumber bukan milik pengguna ini."),
    SOURCE_ACCOUNT_NOT_FOUND(ErrorCodeEnum.VALIDATION_ERROR, "Rekening sumber tidak ditemukan."),
    SOURCE_ACCOUNT_INACTIVE(ErrorCodeEnum.ACCOUNT_INACTIVE, "Rekening sumber tidak aktif atau dibekukan."),
    INTERNAL_METHOD_HOME_BANK_ONLY(ErrorCodeEnum.VALIDATION_ERROR, "Metode INTERNAL hanya berlaku untuk transfer sesama BNI."),
    AMOUNT_BELOW_METHOD_MIN(ErrorCodeEnum.VALIDATION_ERROR, "Nominal transfer di bawah batas minimum metode transfer."),
    AMOUNT_ABOVE_METHOD_MAX(ErrorCodeEnum.VALIDATION_ERROR, "Nominal transfer melebihi batas maksimum metode transfer."),
    DAILY_LIMIT_EXCEEDED(ErrorCodeEnum.VALIDATION_ERROR, "Nominal transfer melebihi batas limit transfer harian rekening."),
    INSUFFICIENT_BALANCE(ErrorCodeEnum.INSUFFICIENT_BALANCE, "Saldo rekening tidak mencukupi untuk transfer + biaya admin."),
    DUPLICATE_TRANSFER(ErrorCodeEnum.DUPLICATE_TRANSACTION, "Transaksi duplikat terdeteksi."),
    UNSUPPORTED_TRANSFER_METHOD(ErrorCodeEnum.VALIDATION_ERROR, "Metode transfer tidak didukung: ");

    private final ErrorCodeEnum errorCode;
    private final String message;

    TransferErrorEnum(ErrorCodeEnum errorCode, String message) {
        this.errorCode = errorCode;
        this.message = message;
    }

    public BusinessException toException() {
        return new BusinessException(errorCode, message);
    }

    public BusinessException toException(Map<String, Object> details) {
        return new BusinessException(errorCode, message, details);
    }

    public BusinessException toExceptionWithSuffix(String suffix) {
        return new BusinessException(errorCode, message + suffix);
    }
}
