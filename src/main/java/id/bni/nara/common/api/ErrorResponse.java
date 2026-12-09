package id.bni.nara.common.api;

import com.fasterxml.jackson.annotation.JsonInclude;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;
import java.util.List;
import java.util.Map;

@JsonInclude(JsonInclude.Include.NON_NULL)
@Schema(description = "Standard error detail object returned inside ApiResponse.error")
public record ErrorResponse(
        @Schema(description = "Application error code (e.g. NARA-4000..NARA-5001)", example = "NARA-4000")
        String errorCode,
        @Schema(description = "Human-readable error message", example = "Invalid request data.")
        String message,
        @Schema(description = "Request URI path that caused the error", example = "/api/v1/auth/login")
        String path,
        @Schema(description = "UTC timestamp when the error occurred")
        Instant timestamp,
        @Schema(description = "Unique trace identifier for log correlation", example = "trc_9a8b7c6d5e4f")
        String traceId,
        @Schema(description = "Field-level validation errors if applicable")
        List<ValidationError> validationErrors,
        @Schema(description = "Additional structured error metadata (e.g. remainingAttempts, lockedUntil, retryAfterSeconds)")
        Map<String, Object> details
) {

    public static Builder builder() {
        return new Builder();
    }

    @Schema(description = "Field validation error detail")
    public record ValidationError(
            @Schema(description = "Invalid request field name", example = "pin")
            String field,
            @Schema(description = "Validation failure reason", example = "PIN must be 6 digits.")
            String message,
            @Schema(description = "Rejected value (always null for sensitive fields such as pin, password, tokens)")
            Object rejectedValue
    ) {
    }

    public static final class Builder {
        private String errorCode;
        private String message;
        private String path;
        private Instant timestamp;
        private String traceId;
        private List<ValidationError> validationErrors;
        private Map<String, Object> details;

        private Builder() {
        }

        public Builder errorCode(String errorCode) {
            this.errorCode = errorCode;
            return this;
        }

        public Builder message(String message) {
            this.message = message;
            return this;
        }

        public Builder path(String path) {
            this.path = path;
            return this;
        }

        public Builder timestamp(Instant timestamp) {
            this.timestamp = timestamp;
            return this;
        }

        public Builder traceId(String traceId) {
            this.traceId = traceId;
            return this;
        }

        public Builder validationErrors(List<ValidationError> validationErrors) {
            this.validationErrors = validationErrors;
            return this;
        }

        public Builder details(Map<String, Object> details) {
            this.details = details;
            return this;
        }

        public ErrorResponse build() {
            return new ErrorResponse(errorCode, message, path, timestamp, traceId, validationErrors, details);
        }
    }
}
