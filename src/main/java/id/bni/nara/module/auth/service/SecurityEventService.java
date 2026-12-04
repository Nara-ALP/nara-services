package id.bni.nara.module.auth.service;

import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class SecurityEventService {

    private final JdbcTemplate jdbcTemplate;

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void recordSecurityEvent(
            String userId,
            String sessionId,
            String draftId,
            String eventType,
            String ipAddress,
            String detailJson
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
                detailJson
        );
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void recordSecurityEvent(String userId, String eventType, String detailJson) {
        recordSecurityEvent(userId, null, null, eventType, null, detailJson);
    }
}
