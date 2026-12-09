package id.bni.nara.common.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.Arrays;
import java.util.List;

@ConfigurationProperties(prefix = "nara.security")
public record SecurityProperties(
        String jwtSecret,
        long accessExpSeconds,
        long refreshExpDays,
        String corsAllowedOrigins
) {
    public List<String> allowedOriginList() {
        if (corsAllowedOrigins == null || corsAllowedOrigins.isBlank()) {
            return List.of("http://localhost:8081", "http://localhost:5173");
        }
        return Arrays.stream(corsAllowedOrigins.split(","))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .toList();
    }
}
