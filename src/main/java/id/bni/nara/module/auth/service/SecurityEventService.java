package id.bni.nara.module.auth.service;

import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

import java.util.Map;

@Service
@RequiredArgsConstructor
public class SecurityEventService {

    private final JdbcTemplate jdbcTemplate;
    private final ObjectMapper objectMapper;

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void recordSecurityEvent(
            String userId,
            String sessionId,
            String draftId,
            String eventType,
            String ipAddress,
            Map<String, Object> detail
    ) {
        jdbcTemplate.update(
                """
                INSERT INTO SECURITY_EVENTS (user_id, session_id, draft_id, event_type, ip_address, detail_json)
                VALUES (?, ?, ?, ?, ?, ?)
                """,
                userId,
                sessionId,
                draftId,
                eventType,
                ipAddress,
                serializeDetail(detail)
        );
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void recordSecurityEvent(String userId, String eventType, Map<String, Object> detail) {
        recordSecurityEvent(userId, null, null, eventType, null, detail);
    }

    private String serializeDetail(Map<String, Object> detail) {
        if (detail == null || detail.isEmpty()) {
            return "{}";
        }
        return objectMapper.writeValueAsString(detail);
    }
}
