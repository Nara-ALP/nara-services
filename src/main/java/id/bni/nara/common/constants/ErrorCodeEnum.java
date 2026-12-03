package id.bni.nara.common.constants;

import org.springframework.http.HttpStatus;

public enum ErrorCodeEnum {

    //client errors
    VALIDATION_ERROR("NARA-4000", "Data permintaan tidak valid.", HttpStatus.BAD_REQUEST),
    UNAUTHORIZED("NARA-4001", "Sesi tidak valid atau sudah berakhir. Silakan login kembali.", HttpStatus.UNAUTHORIZED),
    TOKEN_EXPIRED("NARA-4002", "Sesi login telah berakhir. Memperbarui token...", HttpStatus.UNAUTHORIZED),
    INVALID_PIN("NARA-4003", "PIN yang kamu masukkan salah.", HttpStatus.UNAUTHORIZED),
    FORBIDDEN("NARA-4004", "Akses ditolak. Kamu tidak memiliki izin untuk resource ini.", HttpStatus.FORBIDDEN),
    RECIPIENT_NOT_FOUND("NARA-4005", "Data tidak ditemukan.", HttpStatus.NOT_FOUND),
    DUPLICATE_TRANSACTION("NARA-4006", "Transaksi sudah pernah diproses.", HttpStatus.CONFLICT),
    INSUFFICIENT_BALANCE("NARA-4007", "Saldo rekening tidak mencukupi.", HttpStatus.UNPROCESSABLE_CONTENT),
    PIN_LOCKED("NARA-4008", "PIN kamu diblokir sementara.", HttpStatus.LOCKED),
    RATE_LIMITED("NARA-4009", "Terlalu banyak permintaan. Tunggu sebentar sebelum mencoba lagi.", HttpStatus.TOO_MANY_REQUESTS),

    //Internal Server Error
    UNKNOWN_ERROR("NARA-5000", "Terjadi kesalahan pada sistem. Coba lagi nanti.", HttpStatus.INTERNAL_SERVER_ERROR),
    FEATURE_MAINTENANCE("NARA-5001", "Fitur sedang tidak tersedia.", HttpStatus.SERVICE_UNAVAILABLE),
    ;

    private final String code;
    private final String message;
    private final HttpStatus httpStatus;

    ErrorCodeEnum(String code, String message, HttpStatus httpStatus) {
        this.code = code;
        this.message = message;
        this.httpStatus = httpStatus;
    }

    public String getCode() {
        return code;
    }

    public String getMessage() {
        return message;
    }

    public HttpStatus getHttpStatus() {
        return httpStatus;
    }
}
