package id.bni.nara.common.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Externalized rate-limit policy per POST endpoint path (OCP: tune or add endpoint limits via config
 * without modifying {@link RateLimitFilter}). Falls back to canonical NARA defaults when omitted.
 */
@ConfigurationProperties(prefix = "nara.rate-limit")
public record RateLimitProperties(
        Map<String, Integer> pathLimitsPerMinute,
        Integer maxTrackedKeys
) {

    public static final int DEFAULT_MAX_TRACKED_KEYS = 10_000;

    private static final Map<String, Integer> DEFAULT_PATH_LIMITS = Map.of(
            "/api/v1/auth/login", 20,
            "/api/v1/auth/biometric", 20,
            "/api/v1/transfers/inquiry", 40,
            "/api/v1/assistant/topup-bill/inquiry", 40,
            "/api/v1/transfers/execute", 15,
            "/api/v1/assistant/topup-bill/execute", 15,
            "/api/v1/assistant/chat", 30,
            "/api/v1/assistant/voice", 10,
            "/api/v1/assistant/voice/transcribe", 10
    );

    public RateLimitProperties {
        Map<String, Integer> merged = new LinkedHashMap<>(DEFAULT_PATH_LIMITS);
        if (pathLimitsPerMinute != null) {
            pathLimitsPerMinute.forEach((path, limit) -> {
                if (path != null && !path.isBlank() && limit != null && limit > 0) {
                    merged.put(path.trim(), limit);
                }
            });
        }
        pathLimitsPerMinute = Collections.unmodifiableMap(merged);
        maxTrackedKeys = (maxTrackedKeys != null && maxTrackedKeys > 0)
                ? maxTrackedKeys
                : DEFAULT_MAX_TRACKED_KEYS;
    }

    public static RateLimitProperties defaults() {
        return new RateLimitProperties(null, DEFAULT_MAX_TRACKED_KEYS);
    }

    public Integer limitForPath(String path) {
        return path == null ? null : pathLimitsPerMinute.get(path);
    }
}
