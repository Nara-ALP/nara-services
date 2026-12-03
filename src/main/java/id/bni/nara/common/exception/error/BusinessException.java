package id.bni.nara.common.exception.error;

import id.bni.nara.common.constants.ErrorCodeEnum;
import org.springframework.http.HttpStatus;

import java.util.Map;

public class BusinessException extends RuntimeException {

    private final ErrorCodeEnum errorCode;
    private final HttpStatus httpStatus;
    private final Map<String, Object> details;

    public BusinessException(ErrorCodeEnum errorCode) {
        this(errorCode.getHttpStatus(), errorCode, errorCode.getMessage(), Map.of());
    }

    public BusinessException(ErrorCodeEnum errorCode, Throwable cause) {
        super(errorCode.getMessage(), cause);
        this.errorCode = errorCode;
        this.httpStatus = errorCode.getHttpStatus();
        this.details = Map.of();
    }

    public BusinessException(ErrorCodeEnum errorCode, String message) {
        this(errorCode.getHttpStatus(), errorCode, message, Map.of());
    }

    public BusinessException(ErrorCodeEnum errorCode, String message, Map<String, Object> details) {
        this(errorCode.getHttpStatus(), errorCode, message, details);
    }

    public BusinessException(HttpStatus httpStatus, ErrorCodeEnum errorCode, String message) {
        this(httpStatus, errorCode, message, Map.of());
    }

    public BusinessException(HttpStatus httpStatus, ErrorCodeEnum errorCode, String message, Map<String, Object> details) {
        super(message);
        this.errorCode = errorCode;
        this.httpStatus = httpStatus;
        this.details = details == null ? Map.of() : details;
    }

    public ErrorCodeEnum getErrorCode() {
        return errorCode;
    }

    public HttpStatus getHttpStatus() {
        return httpStatus;
    }

    public Map<String, Object> getDetails() {
        return details;
    }
}
