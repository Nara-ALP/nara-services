package id.bni.nara.common.constants;

import lombok.Getter;
import org.springframework.http.HttpStatus;

@Getter
public enum ErrorCodeEnum {

    //client errors
    VALIDATION_ERROR("NARA-4000", "Invalid request data.", HttpStatus.BAD_REQUEST),
    UNAUTHORIZED("NARA-4001", "Invalid or expired session. Please log in again.", HttpStatus.UNAUTHORIZED),
    TOKEN_EXPIRED("NARA-4002", "Session has expired. Refreshing token...", HttpStatus.UNAUTHORIZED),
    INVALID_PIN("NARA-4003", "The PIN you entered is incorrect.", HttpStatus.UNAUTHORIZED),
    FORBIDDEN("NARA-4004", "Access denied. You do not have permission for this resource.", HttpStatus.FORBIDDEN),
    RECIPIENT_NOT_FOUND("NARA-4005", "Data not found.", HttpStatus.NOT_FOUND),
    DUPLICATE_TRANSACTION("NARA-4006", "Transaction has already been processed.", HttpStatus.CONFLICT),
    INSUFFICIENT_BALANCE("NARA-4007", "Insufficient account balance.", HttpStatus.UNPROCESSABLE_CONTENT),
    PIN_LOCKED("NARA-4008", "Your PIN is temporarily locked.", HttpStatus.LOCKED),
    RATE_LIMITED("NARA-4009", "Too many requests. Please wait a moment before trying again.", HttpStatus.TOO_MANY_REQUESTS),
    INVALID_CREDENTIALS("NARA-4010", "Invalid email or PIN.", HttpStatus.UNAUTHORIZED),
    ACCOUNT_INACTIVE("NARA-4011", "Account is inactive or locked. Please contact BNI support.", HttpStatus.FORBIDDEN),
    INVALID_BIOMETRIC_TOKEN("NARA-4012", "Invalid biometric token.", HttpStatus.UNAUTHORIZED),
    BIOMETRIC_DEVICE_NOT_ENROLLED("NARA-4013", "Device is not enrolled for biometric login. Please log in with PIN.", HttpStatus.UNAUTHORIZED),
    USER_NOT_FOUND("NARA-4014", "User not found.", HttpStatus.UNAUTHORIZED),
    CREDENTIAL_NOT_FOUND("NARA-4015", "User credentials not found.", HttpStatus.UNAUTHORIZED),
    INVALID_REFRESH_TOKEN("NARA-4016", "Invalid refresh token.", HttpStatus.UNAUTHORIZED),
    SESSION_INVALID("NARA-4017", "Invalid session. Please log in again.", HttpStatus.UNAUTHORIZED),
    REFRESH_TOKEN_EXPIRED("NARA-4018", "Refresh token has expired. Please log in again.", HttpStatus.UNAUTHORIZED),
    RESOURCE_NOT_FOUND("NARA-4019", "Resource or endpoint not found.", HttpStatus.NOT_FOUND),
    METHOD_NOT_ALLOWED("NARA-4020", "HTTP method is not allowed for this endpoint.", HttpStatus.METHOD_NOT_ALLOWED),
    INVALID_REQUEST_FORMAT("NARA-4021", "Invalid request format or missing required header.", HttpStatus.BAD_REQUEST),
    INVALID_DATE_FORMAT("NARA-4022", "Invalid date or period format. Use YYYY-MM-DD or YYYY-MM.", HttpStatus.BAD_REQUEST),
    MAX_UPLOAD_SIZE_EXCEEDED("NARA-4023", "Uploaded audio file exceeds the maximum limit of 5MB.", HttpStatus.BAD_REQUEST),
    DUPLICATE_CODE("NARA-4024", "Code or alias is already in use.", HttpStatus.CONFLICT),

    //Internal Server Error
    UNKNOWN_ERROR("NARA-5000", "An internal system error occurred. Please try again later.", HttpStatus.INTERNAL_SERVER_ERROR),
    FEATURE_MAINTENANCE("NARA-5001", "Feature is currently unavailable.", HttpStatus.SERVICE_UNAVAILABLE),
    ;

    private final String code;
    private final String message;
    private final HttpStatus httpStatus;

    ErrorCodeEnum(String code, String message, HttpStatus httpStatus) {
        this.code = code;
        this.message = message;
        this.httpStatus = httpStatus;
    }
}
