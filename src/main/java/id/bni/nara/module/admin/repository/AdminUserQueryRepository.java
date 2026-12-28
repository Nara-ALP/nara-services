package id.bni.nara.module.admin.repository;

import id.bni.nara.common.util.WibTimeUtil;
import id.bni.nara.module.admin.model.dto.response.AdminUserItemDto;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static id.bni.nara.module.admin.support.AdminSupport.iso;

/**
 * Read-only SQL repository for the Admin Nasabah directory ({@code USERS} + {@code USER_CREDENTIALS}).
 * Keeps raw {@link JdbcTemplate} queries strictly inside the repository layer (SRP).
 */
@Repository
@RequiredArgsConstructor
public class AdminUserQueryRepository {

    public static final String PIN_LOCKED_PREDICATE =
            "c.pin_locked_until IS NOT NULL AND c.pin_locked_until > SYSTIMESTAMP";

    private static final String FROM_CLAUSE =
            " FROM USERS u LEFT JOIN USER_CREDENTIALS c ON c.user_id = u.id";

    private final JdbcTemplate jdbcTemplate;

    public long countUsers(String whereClause, List<Object> params) {
        Long total = jdbcTemplate.queryForObject(
                "SELECT COUNT(*)" + FROM_CLAUSE + whereClause,
                Long.class,
                params.toArray()
        );
        return total != null ? total : 0L;
    }

    public List<AdminUserItemDto> findUsersPage(String whereClause, List<Object> params, long offset, int size) {
        List<Object> pageParams = new ArrayList<>(params);
        pageParams.add(offset);
        pageParams.add(size);
        return jdbcTemplate.query(
                """
                SELECT u.id, u.full_name, u.email, u.role, u.status, u.created_at, c.pin_locked_until,
                       (SELECT MAX(s.created_at) FROM AUTH_SESSIONS s WHERE s.user_id = u.id) AS last_login_at
                """ + FROM_CLAUSE + whereClause + " ORDER BY u.created_at DESC, u.id ASC OFFSET ? ROWS FETCH NEXT ? ROWS ONLY",
                (rs, rowNum) -> new AdminUserItemDto(
                        rs.getString("id"),
                        rs.getString("full_name"),
                        rs.getString("email"),
                        rs.getString("role"),
                        rs.getString("status"),
                        activePinLock(rs),
                        iso(rs.getObject("last_login_at", OffsetDateTime.class)),
                        iso(rs.getObject("created_at", OffsetDateTime.class))
                ),
                pageParams.toArray()
        );
    }

    public Map<String, Integer> findStatusCounts() {
        Map<String, Object> row = jdbcTemplate.queryForMap(
                """
                SELECT COUNT(*) AS all_cnt,
                       COALESCE(SUM(CASE WHEN u.status = 'ACTIVE' THEN 1 ELSE 0 END), 0) AS active_cnt,
                       COALESCE(SUM(CASE WHEN u.status = 'LOCKED' THEN 1 ELSE 0 END), 0) AS locked_cnt,
                       COALESCE(SUM(CASE WHEN u.status = 'CLOSED' THEN 1 ELSE 0 END), 0) AS closed_cnt,
                       COALESCE(SUM(CASE WHEN %s THEN 1 ELSE 0 END), 0) AS pin_locked_cnt
                FROM USERS u LEFT JOIN USER_CREDENTIALS c ON c.user_id = u.id
                """.formatted(PIN_LOCKED_PREDICATE)
        );
        Map<String, Integer> counts = new LinkedHashMap<>();
        counts.put("ALL", ((Number) row.get("ALL_CNT")).intValue());
        counts.put("ACTIVE", ((Number) row.get("ACTIVE_CNT")).intValue());
        counts.put("LOCKED", ((Number) row.get("LOCKED_CNT")).intValue());
        counts.put("CLOSED", ((Number) row.get("CLOSED_CNT")).intValue());
        counts.put("PIN_LOCKED", ((Number) row.get("PIN_LOCKED_CNT")).intValue());
        return counts;
    }

    private static String activePinLock(ResultSet rs) throws SQLException {
        OffsetDateTime lockedUntil = rs.getObject("pin_locked_until", OffsetDateTime.class);
        if (lockedUntil == null || !lockedUntil.isAfter(WibTimeUtil.nowWib())) {
            return null;
        }
        return WibTimeUtil.toIsoWib(lockedUntil);
    }
}
