package id.bni.nara.module.insights.repository;

import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import java.time.OffsetDateTime;
import java.util.List;

/**
 * Read-only aggregate queries over the {@code v_all_transactions} view (transfers + e-wallet top-ups).
 * Plain SQL instead of JPA: it is a view, the queries are GROUP BY aggregates, and the account filter is optional.
 */
@Repository
@RequiredArgsConstructor
public class InsightsTransactionRepository {

    private final NamedParameterJdbcTemplate jdbc;

    /** Total amount per entry_type (CREDIT / DEBIT) in the period. */
    public List<EntryTypeTotal> sumByEntryType(String userId, String periodYm, List<String> accountIds) {
        MapSqlParameterSource params = baseParams(userId, periodYm, accountIds);
        String sql = "SELECT entry_type, COALESCE(SUM(amount), 0) AS total_amt FROM v_all_transactions"
                + baseFilter(accountIds)
                + " GROUP BY entry_type";
        return jdbc.query(sql, params, (rs, rowNum) -> new EntryTypeTotal(
                rs.getString("entry_type"),
                rs.getLong("total_amt")
        ));
    }

    /** Total amount and count per category for one entry_type, largest first. */
    public List<CategoryTotal> sumByCategory(String userId, String periodYm, List<String> accountIds, String entryType) {
        MapSqlParameterSource params = baseParams(userId, periodYm, accountIds).addValue("entryType", entryType);
        String sql = "SELECT category_code, COALESCE(SUM(amount), 0) AS total_amt, COUNT(*) AS tx_count"
                + " FROM v_all_transactions"
                + baseFilter(accountIds)
                + " AND entry_type = :entryType"
                + " GROUP BY category_code ORDER BY total_amt DESC";
        return jdbc.query(sql, params, (rs, rowNum) -> new CategoryTotal(
                rs.getString("category_code"),
                rs.getLong("total_amt"),
                rs.getInt("tx_count")
        ));
    }

    /** Transactions of one category and entry_type in the period, newest first. */
    public List<TransactionRow> findByCategory(
            String userId, String periodYm, List<String> accountIds, String categoryCode, String entryType
    ) {
        MapSqlParameterSource params = baseParams(userId, periodYm, accountIds)
                .addValue("categoryCode", categoryCode)
                .addValue("entryType", entryType);
        String sql = """
                SELECT ledger_entry_id, account_id, period_ym, created_at, entry_type,
                       category_code, merchant_name, description, method_code, status, amount
                FROM v_all_transactions
                """
                + baseFilter(accountIds)
                + " AND category_code = :categoryCode AND entry_type = :entryType"
                + " ORDER BY created_at DESC";
        return jdbc.query(sql, params, (rs, rowNum) -> new TransactionRow(
                rs.getLong("ledger_entry_id"),
                rs.getString("account_id"),
                rs.getString("period_ym"),
                rs.getObject("created_at", OffsetDateTime.class),
                rs.getString("entry_type"),
                rs.getString("merchant_name"),
                rs.getString("description"),
                rs.getString("method_code"),
                rs.getString("status"),
                rs.getBigDecimal("amount").longValue()
        ));
    }

    private static String baseFilter(List<String> accountIds) {
        String filter = " WHERE user_id = :userId AND period_ym = :periodYm";
        return accountIds.isEmpty() ? filter : filter + " AND account_id IN (:accountIds)";
    }

    private static MapSqlParameterSource baseParams(String userId, String periodYm, List<String> accountIds) {
        MapSqlParameterSource params = new MapSqlParameterSource()
                .addValue("userId", userId)
                .addValue("periodYm", periodYm);
        if (!accountIds.isEmpty()) {
            params.addValue("accountIds", accountIds);
        }
        return params;
    }

    public record EntryTypeTotal(String entryType, long amount) {}

    public record CategoryTotal(String categoryCode, long amount, int transactionCount) {}

    public record TransactionRow(
            long ledgerEntryId,
            String accountId,
            String periodYm,
            OffsetDateTime createdAt,
            String entryType,
            String merchantName,
            String description,
            String methodCode,
            String status,
            long amount
    ) {}
}
