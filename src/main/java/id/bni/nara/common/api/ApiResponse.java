package id.bni.nara.common.api;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.time.Instant;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record ApiResponse<T>(
        boolean success,
        T data,
        ErrorResponse error,
        Pagination pagination,
        Instant timestamp,
        String traceId
) {

    // ==================== SUCCESS FACTORIES ====================
    public static <T> ApiResponse<T> success(T data) {
        return new ApiResponse<>(true, data, null, null, Instant.now(), null);
    }

    public static <T> ApiResponse<T> success(T data, Pagination pagination) {
        return new ApiResponse<>(true, data, null, pagination, Instant.now(), null);
    }

    // ==================== ERROR FACTORIES ====================
    public static <T> ApiResponse<T> error(ErrorResponse errorResponse) {
        return new ApiResponse<>(false, null, errorResponse, null, Instant.now(), null);
    }

    public static <T> ApiResponse<T> error(ErrorResponse errorResponse, String traceId) {
        return new ApiResponse<>(false, null, errorResponse, null, Instant.now(), traceId);
    }
}
