package id.bni.nara.module.admin.repository;

import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * Read-only SQL repository for querying append-only {@code SECURITY_EVENTS} audit logs.
 * Keeps raw {@link JdbcTemplate} queries strictly inside the repository layer (SRP).
 */
@Repository
@RequiredArgsConstructor
public class AdminSecurityAuditRepository {

    public record SecurityEventRow(
            long id,
            String userId,
            String eventType,
            String ipAddress,
            String detailJson,
            OffsetDateTime createdAt,
            String fullName
    ) {
    }

    private final JdbcTemplate jdbcTemplate;

    public long countSecurityEvents(String whereClause, List<Object> params) {
        Long total = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM SECURITY_EVENTS e" + whereClause,
                Long.class,
                params.toArray()
        );
        return total != null ? total : 0L;
    }

    public List<SecurityEventRow> findSecurityEvents(
            String whereClause,
            List<Object> baseParams,
            boolean paged,
            long offset,
            int fetchSize
    ) {
        String select = """
                SELECT e.id, e.user_id, e.event_type, e.ip_address, e.detail_json, e.created_at, u.full_name
                FROM SECURITY_EVENTS e
                LEFT JOIN USERS u ON u.id = e.user_id
                """;
        List<Object> queryParams = new ArrayList<>(baseParams);
        String tail;
        if (paged) {
            tail = " ORDER BY e.created_at DESC, e.id DESC OFFSET ? ROWS FETCH NEXT ? ROWS ONLY";
            queryParams.add(offset);
            queryParams.add(fetchSize);
        } else {
            tail = " ORDER BY e.created_at DESC FETCH FIRST ? ROWS ONLY";
            queryParams.add(fetchSize);
        }
        return jdbcTemplate.query(
                select + whereClause + tail,
                (rs, rowNum) -> new SecurityEventRow(
                        rs.getLong("id"),
                        rs.getString("user_id"),
                        rs.getString("event_type"),
                        rs.getString("ip_address"),
                        rs.getString("detail_json"),
                        rs.getObject("created_at", OffsetDateTime.class),
                        rs.getString("full_name")
                ),
                queryParams.toArray()
        );
    }
}
