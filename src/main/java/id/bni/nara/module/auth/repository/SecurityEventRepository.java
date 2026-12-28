package id.bni.nara.module.auth.repository;

import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

/**
 * Append-only SQL repository for {@code SECURITY_EVENTS}.
 * Keeps raw {@link JdbcTemplate} persistence strictly inside the repository layer (SRP).
 */
@Repository
@RequiredArgsConstructor
public class SecurityEventRepository {

    private final JdbcTemplate jdbcTemplate;

    public void insert(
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
}
