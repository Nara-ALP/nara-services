package id.bni.nara.common.api;

import java.util.Map;

public record ApiErrorDetail(
        ErrorCode code,
        Map<String, Object> details
) {
    public ApiErrorDetail(ErrorCode code) {
        this(code, Map.of());
    }
}
