package id.bni.nara.common.exception;

import id.bni.nara.common.api.ApiResponse;
import id.bni.nara.common.api.ErrorResponse;
import id.bni.nara.common.constants.ErrorCodeEnum;
import id.bni.nara.common.exception.error.BusinessException;
import jakarta.persistence.OptimisticLockException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.ConstraintViolationException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.CannotAcquireLockException;
import org.springframework.dao.PessimisticLockingFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.validation.FieldError;
import org.springframework.web.HttpMediaTypeNotAcceptableException;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingRequestHeaderException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.support.MissingServletRequestPartException;
import org.springframework.web.servlet.NoHandlerFoundException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler {

    /**
     * Request fields whose rejected value must never be echoed back in validation errors.
     */
    private static final Set<String> SENSITIVE_FIELDS =
            Set.of("pin", "password", "refreshtoken", "biometrictoken", "authorization");

    @ExceptionHandler(BusinessException.class)
    public ResponseEntity<ApiResponse<Void>> handleBusinessException(
            BusinessException ex,
            HttpServletRequest request
    ) {
        return buildErrorResponse(ex.getErrorCode(), ex.getHttpStatus(), ex.getMessage(), ex.getDetails(), null, request);
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ApiResponse<Void>> handleMethodArgumentNotValid(
            MethodArgumentNotValidException ex,
            HttpServletRequest request
    ) {
        List<ErrorResponse.ValidationError> validationErrors = ex.getBindingResult()
                .getFieldErrors()
                .stream()
                .map(this::mapFieldError)
                .toList();
        String firstMsg = ex.getBindingResult().getFieldErrors().stream()
                .findFirst()
                .map(FieldError::getDefaultMessage)
                .orElse(ErrorCodeEnum.VALIDATION_ERROR.getMessage());
        return buildErrorResponse(ErrorCodeEnum.VALIDATION_ERROR, ErrorCodeEnum.VALIDATION_ERROR.getHttpStatus(),
                firstMsg, null, validationErrors, request);
    }

    @ExceptionHandler(ConstraintViolationException.class)
    public ResponseEntity<ApiResponse<Void>> handleConstraintViolation(
            ConstraintViolationException ex,
            HttpServletRequest request
    ) {
        String message = ex.getConstraintViolations() == null
                ? ErrorCodeEnum.VALIDATION_ERROR.getMessage()
                : ex.getConstraintViolations().stream()
                        .map(ConstraintViolation::getMessage)
                        .filter(msg -> msg != null && !msg.isBlank())
                        .findFirst()
                        .orElse(ErrorCodeEnum.VALIDATION_ERROR.getMessage());
        return buildErrorResponse(ErrorCodeEnum.VALIDATION_ERROR, ErrorCodeEnum.VALIDATION_ERROR.getHttpStatus(),
                message, null, null, request);
    }

    @ExceptionHandler({
            HttpMessageNotReadableException.class,
            MissingRequestHeaderException.class,
            MissingServletRequestParameterException.class,
            MissingServletRequestPartException.class,
            MethodArgumentTypeMismatchException.class,
            IllegalArgumentException.class
    })
    public ResponseEntity<ApiResponse<Void>> handleBadRequest(
            Exception ex,
            HttpServletRequest request
    ) {
        return buildErrorResponse(ErrorCodeEnum.INVALID_REQUEST_FORMAT, request);
    }

    @ExceptionHandler(DateTimeParseException.class)
    public ResponseEntity<ApiResponse<Void>> handleDateTimeParseException(
            DateTimeParseException ex,
            HttpServletRequest request
    ) {
        return buildErrorResponse(ErrorCodeEnum.INVALID_DATE_FORMAT, request);
    }

    @ExceptionHandler({NoResourceFoundException.class, NoHandlerFoundException.class})
    public ResponseEntity<ApiResponse<Void>> handleNotFound(
            Exception ex,
            HttpServletRequest request
    ) {
        return buildErrorResponse(ErrorCodeEnum.RESOURCE_NOT_FOUND, request);
    }

    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    public ResponseEntity<ApiResponse<Void>> handleMethodNotSupported(
            HttpRequestMethodNotSupportedException ex,
            HttpServletRequest request
    ) {
        return buildErrorResponse(ErrorCodeEnum.METHOD_NOT_ALLOWED, request);
    }

    @ExceptionHandler(HttpMediaTypeNotSupportedException.class)
    public ResponseEntity<ApiResponse<Void>> handleMediaTypeNotSupported(
            HttpMediaTypeNotSupportedException ex,
            HttpServletRequest request
    ) {
        return buildErrorResponse(
                ErrorCodeEnum.INVALID_REQUEST_FORMAT,
                HttpStatus.UNSUPPORTED_MEDIA_TYPE,
                "Content-Type tidak didukung untuk endpoint ini.",
                null,
                null,
                request
        );
    }

    @ExceptionHandler(HttpMediaTypeNotAcceptableException.class)
    public ResponseEntity<ApiResponse<Void>> handleMediaTypeNotAcceptable(
            HttpMediaTypeNotAcceptableException ex,
            HttpServletRequest request
    ) {
        return buildErrorResponse(
                ErrorCodeEnum.INVALID_REQUEST_FORMAT,
                HttpStatus.NOT_ACCEPTABLE,
                "Format respons yang diminta (Accept header) tidak didukung.",
                null,
                null,
                request
        );
    }

    @ExceptionHandler({
            ObjectOptimisticLockingFailureException.class,
            OptimisticLockException.class,
            PessimisticLockingFailureException.class,
            CannotAcquireLockException.class
    })
    public ResponseEntity<ApiResponse<Void>> handleConcurrencyLockConflict(
            Exception ex,
            HttpServletRequest request
    ) {
        return buildErrorResponse(
                ErrorCodeEnum.DUPLICATE_TRANSACTION,
                HttpStatus.CONFLICT,
                "Transaksi sedang diproses bersamaan. Silakan coba lagi beberapa saat.",
                null,
                null,
                request
        );
    }

    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public ResponseEntity<ApiResponse<Void>> handleMaxUpload(
            MaxUploadSizeExceededException ex,
            HttpServletRequest request
    ) {
        return buildErrorResponse(ErrorCodeEnum.MAX_UPLOAD_SIZE_EXCEEDED, request);
    }

    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<ApiResponse<Void>> handleAccessDenied(
            AccessDeniedException ex,
            HttpServletRequest request
    ) {
        return buildErrorResponse(ErrorCodeEnum.FORBIDDEN, request);
    }

    @ExceptionHandler(AuthenticationException.class)
    public ResponseEntity<ApiResponse<Void>> handleAuthenticationException(
            AuthenticationException ex,
            HttpServletRequest request
    ) {
        return buildErrorResponse(ErrorCodeEnum.UNAUTHORIZED, request);
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiResponse<Void>> handleUnexpectedException(
            Exception ex,
            HttpServletRequest request
    ) {
        String traceId = ErrorResponseFactory.generateTraceId();

        log.error("[UnexpectedException] traceId={}, type={}, message={}, path={}",
                traceId, ex.getClass().getSimpleName(), ex.getMessage(), request.getRequestURI(), ex);

        ErrorResponse errorResponse = ErrorResponseFactory.build(
                ErrorCodeEnum.UNKNOWN_ERROR,
                ErrorCodeEnum.UNKNOWN_ERROR.getMessage(),
                request.getRequestURI(),
                traceId
        );
        return ResponseEntity
                .status(ErrorCodeEnum.UNKNOWN_ERROR.getHttpStatus())
                .body(ApiResponse.error(errorResponse));
    }

    private ErrorResponse.ValidationError mapFieldError(FieldError fieldError) {
        boolean sensitive = SENSITIVE_FIELDS.contains(fieldError.getField().toLowerCase());
        return new ErrorResponse.ValidationError(
                fieldError.getField(),
                fieldError.getDefaultMessage(),
                sensitive ? null : fieldError.getRejectedValue()
        );
    }

    private ResponseEntity<ApiResponse<Void>> buildErrorResponse(
            ErrorCodeEnum errorCode,
            HttpServletRequest request
    ) {
        return buildErrorResponse(errorCode, errorCode.getHttpStatus(), errorCode.getMessage(), null, null, request);
    }

    private ResponseEntity<ApiResponse<Void>> buildErrorResponse(
            ErrorCodeEnum errorCode,
            HttpStatus status,
            String message,
            Map<String, Object> details,
            List<ErrorResponse.ValidationError> validationErrors,
            HttpServletRequest request
    ) {
        String traceId = ErrorResponseFactory.generateTraceId();

        log.warn("[{}] traceId={}, message={}, path={}",
                errorCode.name(), traceId, message, request.getRequestURI());

        ErrorResponse errorResponse = ErrorResponseFactory.build(
                errorCode, message, request.getRequestURI(), traceId, details, validationErrors);
        return ResponseEntity
                .status(status)
                .body(ApiResponse.error(errorResponse));
    }
}
