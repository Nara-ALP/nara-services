package id.bni.nara.common.config;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.jspecify.annotations.NonNull;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.regex.Pattern;

@Component
public class PiiRedactionLoggingFilter extends OncePerRequestFilter {

    private static final Logger log = LoggerFactory.getLogger(PiiRedactionLoggingFilter.class);
    private static final Pattern SENSITIVE_JSON_PATTERN = Pattern.compile(
            "\"(pin|password|refreshToken|biometricToken|authorization)\"\\s*:\\s*\"[^\"]*\"",
            Pattern.CASE_INSENSITIVE
    );

    public static String redact(String raw) {
        if (raw == null || raw.isBlank()) {
            return raw;
        }
        return SENSITIVE_JSON_PATTERN.matcher(raw).replaceAll("\"$1\":\"[REDACTED]\"");
    }

    @Override
    protected void doFilterInternal(
            @NonNull HttpServletRequest request,
            @NonNull HttpServletResponse response,
            FilterChain filterChain
    ) throws ServletException, IOException {
        long startNs = System.nanoTime();
        try {
            filterChain.doFilter(request, response);
        } finally {
            long elapsedMs = (System.nanoTime() - startNs) / 1_000_000L;
            String deviceId = request.getHeader("X-Device-Id");
            if (log.isInfoEnabled() && !request.getRequestURI().startsWith("/actuator")) {
                log.info("API {} {} -> {} ({}ms, device={})",
                        request.getMethod(),
                        request.getRequestURI(),
                        response.getStatus(),
                        elapsedMs,
                        deviceId != null ? deviceId : "-");
            }
        }
    }
}
