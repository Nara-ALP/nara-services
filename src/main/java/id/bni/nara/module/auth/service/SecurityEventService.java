package id.bni.nara.module.auth.service;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class SecurityEventService {

    private final JdbcTemplate jdbcTemplate;

    public SecurityEventService(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void log(String userId, String sessionId, String draftId, String eventType, String ipAddress, String detailJson) {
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
    public void log(String userId, String eventType, String detailJson) {
        log(userId, null, null, eventType, null, detailJson);
    }
}
