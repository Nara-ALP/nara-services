package id.bni.nara.module.wrapped.repository;

import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import java.time.OffsetDateTime;
import java.util.List;

/** Read-only access to the {@code v_all_transactions} view for wondr Wrapped (plain SQL: it is a view). */
@Repository
@RequiredArgsConstructor
public class WrappedTransactionRepository {

    private final NamedParameterJdbcTemplate jdbc;

    /** All transactions of the user in the period, newest first. */
    public List<TransactionRow> findByPeriod(String userId, String periodYm) {
        String sql = """
                SELECT entry_type, category_code, merchant_name, amount, created_at,
                       counterparty_name, counterparty_bank
                FROM v_all_transactions
                WHERE user_id = :userId AND period_ym = :periodYm
                ORDER BY created_at DESC
                """;
        MapSqlParameterSource params = new MapSqlParameterSource()
                .addValue("userId", userId)
                .addValue("periodYm", periodYm);
        return jdbc.query(sql, params, (rs, rowNum) -> new TransactionRow(
                rs.getString("entry_type"),
                rs.getString("category_code"),
                rs.getString("merchant_name"),
                rs.getBigDecimal("amount").longValue(),
                rs.getObject("created_at", OffsetDateTime.class),
                rs.getString("counterparty_name"),
                rs.getString("counterparty_bank")
        ));
    }

    public record TransactionRow(
            String entryType,
            String categoryCode,
            String merchantName,
            long amount,
            OffsetDateTime createdAt,
            String counterpartyName,
            String counterpartyBank
    ) {}
}
