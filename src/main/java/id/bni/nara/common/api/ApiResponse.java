package id.bni.nara.common.api;

import com.fasterxml.jackson.annotation.JsonInclude;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;

@JsonInclude(JsonInclude.Include.NON_NULL)
@Schema(description = "Standard envelope response for all NARA REST API endpoints")
public record ApiResponse<T>(
        @Schema(description = "Indicates whether the request succeeded", example = "true")
        boolean success,
        @Schema(description = "Response payload on success (null on error or void operations)")
        T data,
        @Schema(description = "Error details when success is false")
        ErrorResponse error,
        @Schema(description = "Optional pagination metadata")
        Pagination pagination,
        @Schema(description = "UTC response timestamp in ISO-8601 format")
        Instant timestamp,
        @Schema(description = "Optional correlation trace ID")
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
