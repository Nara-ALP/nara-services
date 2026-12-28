package id.bni.nara.module.admin.repository;

import id.bni.nara.common.util.CategoryMetaCatalog;
import id.bni.nara.module.admin.model.dto.response.CategoryAmountDto;
import id.bni.nara.module.admin.model.dto.response.CategoryVolumeDto;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;

/**
 * Read-only SQL repository for Web Admin dashboard analytics and AI routing metrics.
 * Keeps raw {@link JdbcTemplate} queries strictly inside the repository layer (SRP).
 */
@Repository
@RequiredArgsConstructor
public class AdminAnalyticsRepository {

    private final JdbcTemplate jdbcTemplate;

    public Map<String, Object> findUserStatusTotals() {
        return jdbcTemplate.queryForMap(
                """
                SELECT COUNT(*) AS total_cnt,
                       COALESCE(SUM(CASE WHEN status = 'ACTIVE' THEN 1 ELSE 0 END), 0) AS active_cnt,
                       COALESCE(SUM(CASE WHEN status = 'LOCKED' THEN 1 ELSE 0 END), 0) AS locked_cnt
                FROM USERS
                """
        );
    }

    public Map<String, Object> findAllTransactionTotals() {
        return jdbcTemplate.queryForMap(
                "SELECT COUNT(*) AS cnt, COALESCE(SUM(amount), 0) AS vol FROM v_all_transactions"
        );
    }

    public Integer countAllUserQuests() {
        return jdbcTemplate.queryForObject("SELECT COUNT(*) FROM USER_QUESTS", Integer.class);
    }

    public Integer countClaimedUserQuests() {
        return jdbcTemplate.queryForObject("SELECT COUNT(*) FROM USER_QUESTS WHERE status = 'CLAIMED'", Integer.class);
    }

    public Integer countActiveUserQuests() {
        return jdbcTemplate.queryForObject("SELECT COUNT(*) FROM USER_QUESTS WHERE status = 'ACTIVE'", Integer.class);
    }

    public Integer countClaimedUserQuestsSince(OffsetDateTime windowStart) {
        return jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM USER_QUESTS WHERE status = 'CLAIMED' AND claimed_at >= ?",
                Integer.class,
                windowStart
        );
    }

    public List<CategoryVolumeDto> findTopDebitCategories() {
        return jdbcTemplate.query(
                """
                SELECT category_code, COALESCE(SUM(amount), 0) AS total_amt, COUNT(*) AS cnt
                FROM v_all_transactions
                WHERE entry_type = 'DEBIT'
                GROUP BY category_code
                ORDER BY total_amt DESC
                FETCH FIRST 5 ROWS ONLY
                """,
                (rs, rowNum) -> {
                    String code = rs.getString("category_code");
                    return new CategoryVolumeDto(
                            code,
                            CategoryMetaCatalog.get(code).name(),
                            rs.getBigDecimal("total_amt").longValue(),
                            rs.getInt("cnt")
                    );
                }
        );
    }

    public Integer countCustomers() {
        return jdbcTemplate.queryForObject("SELECT COUNT(*) FROM USERS WHERE role = 'CUSTOMER'", Integer.class);
    }

    public Integer countCustomersCreatedSince(OffsetDateTime windowStart) {
        return jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM USERS WHERE role = 'CUSTOMER' AND created_at >= ?",
                Integer.class,
                windowStart
        );
    }

    public Map<String, Object> findLockedCustomerCounts() {
        return jdbcTemplate.queryForMap(
                """
                SELECT COALESCE(SUM(CASE WHEN c.pin_locked_until > SYSTIMESTAMP THEN 1 ELSE 0 END), 0) AS pin_cnt,
                       COALESCE(SUM(CASE WHEN u.status = 'LOCKED' THEN 1 ELSE 0 END), 0) AS acc_cnt,
                       COALESCE(SUM(CASE WHEN c.pin_locked_until > SYSTIMESTAMP OR u.status = 'LOCKED' THEN 1 ELSE 0 END), 0) AS any_cnt
                FROM USERS u LEFT JOIN USER_CREDENTIALS c ON c.user_id = u.id
                WHERE u.role = 'CUSTOMER'
                """
        );
    }

    public Map<String, Object> findTransactionTotalsInWindow(OffsetDateTime windowStart) {
        if (windowStart != null) {
            return jdbcTemplate.queryForMap(
                    "SELECT COUNT(*) AS cnt, COALESCE(SUM(amount), 0) AS vol FROM v_all_transactions WHERE 1=1 AND created_at >= ?",
                    windowStart
            );
        }
        return jdbcTemplate.queryForMap(
                "SELECT COUNT(*) AS cnt, COALESCE(SUM(amount), 0) AS vol FROM v_all_transactions WHERE 1=1"
        );
    }

    public List<CategoryAmountDto> findDebitVolumeByCategoryInWindow(OffsetDateTime windowStart) {
        String txWindow = windowStart != null ? " AND created_at >= ?" : "";
        Object[] args = windowStart != null ? new Object[]{windowStart} : new Object[0];
        return jdbcTemplate.query(
                """
                SELECT category_code, COALESCE(SUM(amount), 0) AS total_amt
                FROM v_all_transactions
                WHERE entry_type = 'DEBIT'
                """ + txWindow + " GROUP BY category_code ORDER BY total_amt DESC",
                (rs, rowNum) -> new CategoryAmountDto(rs.getString("category_code"), rs.getBigDecimal("total_amt").longValue()),
                args
        );
    }

    public Map<String, Object> findQuestTemplateCounts() {
        return jdbcTemplate.queryForMap(
                """
                SELECT COALESCE(SUM(CASE WHEN is_active = 1 THEN 1 ELSE 0 END), 0) AS active_cnt,
                       COALESCE(SUM(CASE WHEN is_active = 1 AND published_at IS NULL THEN 1 ELSE 0 END), 0) AS unpublished_cnt
                FROM QUEST_TEMPLATES
                """
        );
    }

    public Integer countNewCatalogItemsSince(OffsetDateTime startOfToday) {
        return jdbcTemplate.queryForObject(
                """
                SELECT (SELECT COUNT(*) FROM BANKS WHERE created_at >= ?)
                     + (SELECT COUNT(*) FROM EWALLET_PROVIDERS WHERE created_at >= ?)
                     + (SELECT COUNT(*) FROM BADGE_DEFINITIONS WHERE created_at >= ?)
                     + (SELECT COUNT(*) FROM QUEST_TEMPLATES WHERE created_at >= ?)
                FROM DUAL
                """,
                Integer.class,
                startOfToday, startOfToday, startOfToday, startOfToday
        );
    }

    public List<Map<String, Object>> findAiRoutingTierStats(OffsetDateTime windowStart) {
        String where = windowStart != null ? " WHERE created_at >= ?" : "";
        Object[] args = windowStart != null ? new Object[]{windowStart} : new Object[0];
        return jdbcTemplate.queryForList(
                """
                SELECT routing_tier, COUNT(*) AS cnt, COALESCE(AVG(latency_ms), 0) AS avg_ms
                FROM ASSISTANT_INTENT_LOGS
                """ + where + """

                GROUP BY routing_tier
                ORDER BY cnt DESC
                """,
                args
        );
    }
}
