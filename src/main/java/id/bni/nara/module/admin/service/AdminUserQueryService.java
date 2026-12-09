package id.bni.nara.module.admin.service;

import id.bni.nara.common.api.Pagination;
import id.bni.nara.common.util.WibTimeUtil;
import id.bni.nara.module.admin.model.dto.response.AdminUserItemDto;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import static id.bni.nara.module.admin.support.AdminSupport.*;

/**
 * Read-only customer directory for the Nasabah page. Status filter PIN_LOCKED is derived from
 * USER_CREDENTIALS.pin_locked_until (it is not a stored account status).
 */
@Service
public class AdminUserQueryService {

    public static final int DEFAULT_PAGE_SIZE = 20;
    public static final int MAX_PAGE_SIZE = 100;

    private static final String PIN_LOCKED_PREDICATE = "c.pin_locked_until IS NOT NULL AND c.pin_locked_until > SYSTIMESTAMP";

    private final JdbcTemplate jdbcTemplate;

    public AdminUserQueryService(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public record UserPage(List<AdminUserItemDto> items, Pagination pagination) {}

    @Transactional(readOnly = true)
    public UserPage listUsers(String q, String status, String role, int page, int size) {
        int safePage = Math.max(page, 0);
        int safeSize = Math.min(Math.max(size, 1), MAX_PAGE_SIZE);

        StringBuilder where = new StringBuilder(" WHERE 1=1");
        List<Object> params = new ArrayList<>();
        if (q != null && !q.isBlank()) {
            String like = "%" + q.trim().toUpperCase(Locale.ROOT) + "%";
            where.append(" AND (UPPER(u.full_name) LIKE ? OR UPPER(u.email) LIKE ? OR UPPER(u.id) LIKE ?)");
            params.add(like);
            params.add(like);
            params.add(like);
        }
        if (status != null && !status.isBlank()) {
            String normalized = status.trim().toUpperCase(Locale.ROOT);
            switch (normalized) {
                case "PIN_LOCKED" -> where.append(" AND ").append(PIN_LOCKED_PREDICATE);
                case "ACTIVE", "LOCKED", "CLOSED" -> {
                    where.append(" AND u.status = ?");
                    params.add(normalized);
                }
                default -> throw invalid("status", "Filter status hanya ACTIVE, LOCKED, CLOSED, atau PIN_LOCKED.");
            }
        }
        if (role != null && !role.isBlank()) {
            String normalized = role.trim().toUpperCase(Locale.ROOT);
            if (!"ADMIN".equals(normalized) && !"CUSTOMER".equals(normalized)) {
                throw invalid("role", "Filter role hanya ADMIN atau CUSTOMER.");
            }
            where.append(" AND u.role = ?");
            params.add(normalized);
        }

        String from = " FROM USERS u LEFT JOIN USER_CREDENTIALS c ON c.user_id = u.id";
        Long total = jdbcTemplate.queryForObject("SELECT COUNT(*)" + from + where, Long.class, params.toArray());

        List<Object> pageParams = new ArrayList<>(params);
        pageParams.add((long) safePage * safeSize);
        pageParams.add(safeSize);
        List<AdminUserItemDto> items = jdbcTemplate.query(
                """
                SELECT u.id, u.full_name, u.email, u.role, u.status, u.created_at, c.pin_locked_until,
                       (SELECT MAX(s.created_at) FROM AUTH_SESSIONS s WHERE s.user_id = u.id) AS last_login_at
                """ + from + where + " ORDER BY u.created_at DESC, u.id ASC OFFSET ? ROWS FETCH NEXT ? ROWS ONLY",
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
        return new UserPage(items, pagination(safePage, safeSize, total != null ? total : 0L));
    }

    @Transactional(readOnly = true)
    public Map<String, Integer> statusCounts() {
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

    /** Only report a lock that is still in effect; an expired timestamp means the PIN is usable again. */
    private static String activePinLock(ResultSet rs) throws SQLException {
        OffsetDateTime lockedUntil = rs.getObject("pin_locked_until", OffsetDateTime.class);
        if (lockedUntil == null || !lockedUntil.isAfter(OffsetDateTime.now())) {
            return null;
        }
        return WibTimeUtil.toIsoWib(lockedUntil);
    }
}
