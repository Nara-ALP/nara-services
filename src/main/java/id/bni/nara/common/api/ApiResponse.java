package id.bni.nara.common.api;

import com.fasterxml.jackson.annotation.JsonInclude;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record ApiResponse<T>(
        boolean success,
        String message,
        T data,
        ApiErrorDetail error
) {
    public static <T> ApiResponse<T> ok(T data) {
        return new ApiResponse<>(true, "OK", data, null);
    }

    public static <T> ApiResponse<T> ok(String message, T data) {
        return new ApiResponse<>(true, message, data, null);
    }

    public static <T> ApiResponse<T> error(String message, ErrorCode code) {
        return new ApiResponse<>(false, message, null, new ApiErrorDetail(code));
    }

    public static <T> ApiResponse<T> error(String message, ErrorCode code, java.util.Map<String, Object> details) {
        return new ApiResponse<>(false, message, null, new ApiErrorDetail(code, details));
    }
}
