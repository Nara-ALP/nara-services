package id.bni.nara.common.exception;

import id.bni.nara.common.api.ErrorResponse;
import id.bni.nara.common.constants.ErrorCodeEnum;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Single place that assembles {@link ErrorResponse} bodies, shared by the
 * {@link GlobalExceptionHandler} and the servlet filters that write errors directly.
 */
public final class ErrorResponseFactory {

    private ErrorResponseFactory() {
    }

    public static String generateTraceId() {
        return UUID.randomUUID().toString().replace("-", "").substring(0, 16);
    }

    public static ErrorResponse build(ErrorCodeEnum errorCode, String message, String path, String traceId) {
        return build(errorCode, message, path, traceId, null, null);
    }

    public static ErrorResponse build(
            ErrorCodeEnum errorCode,
            String message,
            String path,
            String traceId,
            Map<String, Object> details,
            List<ErrorResponse.ValidationError> validationErrors
    ) {
        return ErrorResponse.builder()
                .errorCode(errorCode.getCode())
                .message(message != null ? message : errorCode.getMessage())
                .path(path)
                .timestamp(Instant.now())
                .traceId(traceId)
                .validationErrors(validationErrors)
                .details(details == null || details.isEmpty() ? null : details)
                .build();
    }
}
