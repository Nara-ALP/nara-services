package id.bni.nara.module.privacy.repository;

import id.bni.nara.module.privacy.model.constants.PrivacyAuditEventEnum;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import java.time.OffsetDateTime;
import java.util.List;

/**
 * Reads privacy-related rows from SECURITY_EVENTS. That table belongs to the auth module
 * (written by SecurityEventService, no JPA entity), so this stays plain SQL.
 */
@Repository
@RequiredArgsConstructor
public class PrivacyAuditRepository {

    private static final int AUDIT_LIMIT = 10;

    private final NamedParameterJdbcTemplate jdbc;

    /** Newest privacy events of the user (consent updates and memory clears). */
    public List<AuditRow> findRecentByUserId(String userId) {
        String sql = """
                SELECT id, event_type, created_at
                FROM SECURITY_EVENTS
                WHERE user_id = :userId AND event_type IN (:eventTypes)
                ORDER BY created_at DESC
                FETCH FIRST :limit ROWS ONLY
                """;
        MapSqlParameterSource params = new MapSqlParameterSource()
                .addValue("userId", userId)
                .addValue("eventTypes", PrivacyAuditEventEnum.eventTypes())
                .addValue("limit", AUDIT_LIMIT);
        return jdbc.query(sql, params, (rs, rowNum) -> new AuditRow(
                rs.getLong("id"),
                rs.getString("event_type"),
                rs.getObject("created_at", OffsetDateTime.class)
        ));
    }

    public record AuditRow(long id, String eventType, OffsetDateTime createdAt) {}
}
