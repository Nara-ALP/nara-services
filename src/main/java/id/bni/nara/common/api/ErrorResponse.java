package id.bni.nara.common.api;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.time.Instant;
import java.util.List;
import java.util.Map;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record ErrorResponse(
        String errorCode,
        String message,
        String path,
        Instant timestamp,
        String traceId,
        List<ValidationError> validationErrors,
        Map<String, Object> details
) {

    public static Builder builder() {
        return new Builder();
    }

    public record ValidationError(
            String field,
            String message,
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
