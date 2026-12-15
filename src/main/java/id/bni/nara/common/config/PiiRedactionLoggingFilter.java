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
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Component
public class PiiRedactionLoggingFilter extends OncePerRequestFilter {

    private static final Logger log = LoggerFactory.getLogger(PiiRedactionLoggingFilter.class);
    private static final String MASK = "******";

    /** JSON field with a quoted or bare value: {"pin":"123456"}, {"PIN" : 123456}. */
    private static final Pattern SENSITIVE_JSON_PATTERN = Pattern.compile(
            "\"(pin|password|refreshToken|biometricToken|authorization)\"\\s*:\\s*(?:\"([^\"]*)\"|([^,}\\s]+))",
            Pattern.CASE_INSENSITIVE
    );

    /** PIN/password typed in a chat message: "pin saya 123456", "Password: 654321". */
    private static final Pattern FREE_TEXT_SECRET = Pattern.compile(
            "\\b(pin|password|kata sandi|sandi)\\b(\\s*[:=]?\\s*(?:saya|aku|ku|nya|ku:)?\\s*[:=]?\\s*)(\\d{4,8})(?!\\d)",
            Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE
    );

    /** Email addresses anywhere in text or JSON payloads. */
    private static final Pattern EMAIL_PATTERN = Pattern.compile(
            "\\b[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}\\b"
    );

    /** Formatted Indonesian mobile phone numbers with spaces or hyphens: "+62 812-3456-7890", "0812 3456 7890". */
    private static final Pattern FORMATTED_PHONE_PATTERN = Pattern.compile(
            "(?<!\\d)(?:\\+62|62|0)\\s*8\\d{1,3}(?:[\\s-]\\d{2,4}){2,3}(?!\\d)"
    );

    /** Account numbers, NIK, phone numbers: any run of 10+ digits. Amounts like 1500000 stay readable. */
    private static final Pattern LONG_DIGIT_RUN = Pattern.compile("(?<!\\d)\\d{10,}(?!\\d)");
    private static final Pattern NON_DIGIT = Pattern.compile("\\D");

    /**
     * Masks secrets and personal identifiers before a message or payload is logged, stored
     * ({@code ASSISTANT_INTENT_LOGS.message_redacted}), or sent to an external cloud AI provider.
     */
    public static String redact(String raw) {
        if (raw == null || raw.isBlank()) {
            return raw;
        }
        String out = maskJsonFields(raw);
        out = FREE_TEXT_SECRET.matcher(out).replaceAll(m ->
                Matcher.quoteReplacement(m.group(1) + m.group(2) + MASK));
        out = EMAIL_PATTERN.matcher(out).replaceAll(MASK);
        out = FORMATTED_PHONE_PATTERN.matcher(out).replaceAll(m -> {
            String digits = NON_DIGIT.matcher(m.group()).replaceAll("");
            return digits.length() > 3 ? MASK + digits.substring(digits.length() - 3) : MASK;
        });
        out = LONG_DIGIT_RUN.matcher(out).replaceAll(m -> {
            String digits = m.group();
            return MASK + digits.substring(digits.length() - 3);
        });
        return out;
    }

    private static String maskJsonFields(String raw) {
        Matcher m = SENSITIVE_JSON_PATTERN.matcher(raw);
        StringBuilder sb = new StringBuilder();
        while (m.find()) {
            String key = m.group(1);
            String value = m.group(2) != null ? m.group(2) : m.group(3);
            String masked;
            if (key.equalsIgnoreCase("pin") || key.equalsIgnoreCase("password")) {
                masked = MASK;
            } else if (value.regionMatches(true, 0, "Bearer ", 0, 7)) {
                masked = value.substring(0, 7) + keepLastFour(value.substring(7));
            } else {
                masked = keepLastFour(value);
            }
            m.appendReplacement(sb, Matcher.quoteReplacement("\"" + key + "\":\"" + masked + "\""));
        }
        m.appendTail(sb);
        return sb.toString();
    }

    private static String keepLastFour(String token) {
        return token.length() <= 4 ? MASK : MASK + token.substring(token.length() - 4);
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
