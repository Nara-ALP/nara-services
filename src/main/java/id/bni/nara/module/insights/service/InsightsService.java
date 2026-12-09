package id.bni.nara.module.insights.service;

import id.bni.nara.common.util.CategoryMetaCatalog;
import id.bni.nara.common.util.WibTimeUtil;
import id.bni.nara.module.insights.model.dto.RecapSettingsDto;
import id.bni.nara.module.insights.model.dto.response.CategoryTransactionItemDto;
import id.bni.nara.module.insights.model.dto.response.CategoryTransactionsDataDto;
import id.bni.nara.module.insights.model.dto.response.FinancialRecapCategoryDto;
import id.bni.nara.module.insights.model.dto.response.FinancialRecapDataDto;
import id.bni.nara.module.insights.model.dto.response.InsightFeedbackDataDto;
import id.bni.nara.module.insights.model.dto.response.InsightHighlightDataDto;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.sql.Timestamp;
import java.time.OffsetDateTime;
import java.time.YearMonth;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

@Service
public class InsightsService {

    private final JdbcTemplate jdbcTemplate;
    private final Map<String, String> highlightFeedbackStore = new ConcurrentHashMap<>();

    public InsightsService(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public InsightHighlightDataDto getHighlight(String userId) {
        String id = "ins_life_goals_01";
        return new InsightHighlightDataDto(
                id,
                WibTimeUtil.formatShortDate(WibTimeUtil.nowWib()),
                "Banyak yang udah mulai nabung di Life Goals loh!",
                "Mulai nabung otomatis di Life Goals, bunga hingga 2,70%.",
                "Dengan nabung rutin di Life Goals, kamu bisa pastiin keuanganmu teralokasi dengan baik. Selangkah lebih dekat untuk jadiin maumu!\n\nMulai nabung otomatis di Life Goals, bunga hingga 2,70%.",
                null,
                "Buat Life Goals",
                "GROWTH_LIFE_GOALS",
                highlightFeedbackStore.get(userId + ":" + id)
        );
    }

    public InsightFeedbackDataDto submitFeedback(String userId, String highlightId, String feedback) {
        highlightFeedbackStore.put(userId + ":" + highlightId, feedback);
        return new InsightFeedbackDataDto(highlightId, feedback);
    }

    @Transactional(readOnly = true)
    public FinancialRecapDataDto getFinancialRecap(String userId, String period, String accountIdsParam, String typeParam) {
        String resolvedPeriod = (period == null || period.isBlank()) ? WibTimeUtil.currentPeriodYm() : period.trim();
        YearMonth.parse(resolvedPeriod);
        String activeType = "INCOME".equalsIgnoreCase(typeParam) ? "INCOME" : "EXPENSE";
        List<String> accountIds = parseAccountIds(accountIdsParam);

        StringBuilder baseFilter = new StringBuilder(" WHERE user_id = ? AND period_ym = ? ");
        List<Object> params = new ArrayList<>();
        params.add(userId);
        params.add(resolvedPeriod);

        if (!accountIds.isEmpty()) {
            baseFilter.append(" AND account_id IN (")
                    .append(String.join(",", Collections.nCopies(accountIds.size(), "?")))
                    .append(") ");
            params.addAll(accountIds);
        }

        List<Map<String, Object>> totals = jdbcTemplate.queryForList(
                "SELECT entry_type, COALESCE(SUM(amount), 0) AS total_amt FROM v_all_transactions "
                        + baseFilter + " GROUP BY entry_type",
                params.toArray()
        );

        long totalIncome = 0L;
        long totalExpense = 0L;
        for (Map<String, Object> row : totals) {
            String et = String.valueOf(row.get("ENTRY_TYPE"));
            long amt = ((Number) row.get("TOTAL_AMT")).longValue();
            if ("CREDIT".equals(et)) totalIncome = amt;
            else if ("DEBIT".equals(et)) totalExpense = amt;
        }

        String targetEntryType = "INCOME".equals(activeType) ? "CREDIT" : "DEBIT";
        List<Object> catParams = new ArrayList<>(params);
        catParams.add(targetEntryType);

        List<Map<String, Object>> catRows = jdbcTemplate.queryForList(
                "SELECT category_code, COALESCE(SUM(amount), 0) AS total_amt, COUNT(*) AS tx_count "
                        + "FROM v_all_transactions " + baseFilter
                        + " AND entry_type = ? GROUP BY category_code ORDER BY total_amt DESC",
                catParams.toArray()
        );

        long denominator = "INCOME".equals(activeType) ? totalIncome : totalExpense;
        List<FinancialRecapCategoryDto> categories = new ArrayList<>();
        for (Map<String, Object> row : catRows) {
            String code = String.valueOf(row.get("CATEGORY_CODE"));
            long amt = ((Number) row.get("TOTAL_AMT")).longValue();
            int count = ((Number) row.get("TX_COUNT")).intValue();
            double pct = denominator > 0 ? Math.round((amt * 1000.0) / denominator) / 10.0 : 0.0;
            CategoryMetaCatalog.CategoryMeta meta = CategoryMetaCatalog.get(code);
            categories.add(new FinancialRecapCategoryDto(
                    code,
                    meta.name(),
                    amt,
                    pct,
                    count,
                    meta.color(),
                    meta.iconKey()
            ));
        }

        String accountLabel = accountIds.isEmpty()
                ? "Semua tabungan & giro rupiah"
                : accountIds.size() + " rekening dipilih";

        return new FinancialRecapDataDto(
                resolvedPeriod,
                WibTimeUtil.formatPeriodRangeLabel(resolvedPeriod),
                accountLabel,
                totalIncome,
                totalExpense,
                totalIncome - totalExpense,
                activeType,
                categories
        );
    }

    @Transactional(readOnly = true)
    public CategoryTransactionsDataDto getCategoryTransactions(
            String userId, String categoryCode, String period, String accountIdsParam, String typeParam
    ) {
        String resolvedPeriod = (period == null || period.isBlank()) ? WibTimeUtil.currentPeriodYm() : period.trim();
        YearMonth.parse(resolvedPeriod);
        String entryType = "INCOME".equalsIgnoreCase(typeParam) ? "CREDIT" : "DEBIT";
        String normalizedCode = categoryCode.trim().toUpperCase();
        List<String> accountIds = parseAccountIds(accountIdsParam);

        StringBuilder sql = new StringBuilder("""
                SELECT ledger_entry_id, account_id, period_ym, created_at, entry_type,
                       category_code, merchant_name, description, method_code, status, amount
                FROM v_all_transactions
                WHERE user_id = ? AND period_ym = ? AND category_code = ? AND entry_type = ?
                """);
        List<Object> params = new ArrayList<>();
        params.add(userId);
        params.add(resolvedPeriod);
        params.add(normalizedCode);
        params.add(entryType);

        if (!accountIds.isEmpty()) {
            sql.append(" AND account_id IN (")
                    .append(String.join(",", Collections.nCopies(accountIds.size(), "?")))
                    .append(") ");
            params.addAll(accountIds);
        }
        sql.append(" ORDER BY created_at DESC");

        CategoryMetaCatalog.CategoryMeta meta = CategoryMetaCatalog.get(normalizedCode);
        List<CategoryTransactionItemDto> items = jdbcTemplate.query(
                sql.toString(),
                (rs, rowNum) -> {
                    OffsetDateTime createdAt = rs.getObject("created_at", OffsetDateTime.class);
                    String methodCode = rs.getString("method_code");
                    return new CategoryTransactionItemDto(
                            "tx_" + rs.getLong("ledger_entry_id"),
                            rs.getString("account_id"),
                            rs.getString("period_ym"),
                            WibTimeUtil.toIsoWib(createdAt),
                            WibTimeUtil.formatShortDate(createdAt),
                            "CREDIT".equals(rs.getString("entry_type")) ? "INCOME" : "EXPENSE",
                            meta.code(),
                            meta.name(),
                            rs.getString("description") != null ? rs.getString("description") : "Transaksi",
                            rs.getString("merchant_name") != null ? rs.getString("merchant_name") : "-",
                            mapMethodLabel(methodCode),
                            rs.getString("status"),
                            rs.getBigDecimal("amount").longValue()
                    );
                },
                params.toArray()
        );

        long totalAmount = items.stream().mapToLong(CategoryTransactionItemDto::amount).sum();
        return new CategoryTransactionsDataDto(
                meta.code(),
                meta.name(),
                meta.iconKey(),
                meta.color(),
                WibTimeUtil.formatPeriodRangeLabel(resolvedPeriod),
                totalAmount,
                items.size(),
                items
        );
    }

    @Transactional(readOnly = true)
    public RecapSettingsDto getRecapSettings(String userId) {
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                "SELECT start_day_of_month, weekly_highlight_notif, monthly_highlight_notif FROM RECAP_SETTINGS WHERE user_id = ?",
                userId
        );
        if (rows.isEmpty()) {
            return new RecapSettingsDto(1, true, true);
        }
        Map<String, Object> r = rows.getFirst();
        return new RecapSettingsDto(
                ((Number) r.get("START_DAY_OF_MONTH")).intValue(),
                ((Number) r.get("WEEKLY_HIGHLIGHT_NOTIF")).intValue() == 1,
                ((Number) r.get("MONTHLY_HIGHLIGHT_NOTIF")).intValue() == 1
        );
    }

    @Transactional
    public RecapSettingsDto updateRecapSettings(String userId, RecapSettingsDto req) {
        Timestamp now = Timestamp.from(WibTimeUtil.nowWib().toInstant());
        int updated = jdbcTemplate.update(
                """
                UPDATE RECAP_SETTINGS
                SET start_day_of_month = ?, weekly_highlight_notif = ?, monthly_highlight_notif = ?, updated_at = ?
                WHERE user_id = ?
                """,
                req.startDayOfMonth(),
                req.weeklyHighlightEnabled() ? 1 : 0,
                req.monthlyHighlightEnabled() ? 1 : 0,
                now,
                userId
        );
        if (updated == 0) {
            jdbcTemplate.update(
                    """
                    INSERT INTO RECAP_SETTINGS (user_id, start_day_of_month, weekly_highlight_notif, monthly_highlight_notif, updated_at)
                    VALUES (?, ?, ?, ?, ?)
                    """,
                    userId,
                    req.startDayOfMonth(),
                    req.weeklyHighlightEnabled() ? 1 : 0,
                    req.monthlyHighlightEnabled() ? 1 : 0,
                    now
            );
        }
        return req;
    }

    public static String mapMethodLabel(String methodCode) {
        if (methodCode == null) return "Transaksi";
        return switch (methodCode.toUpperCase()) {
            case "INTERNAL", "BI_FAST", "REALTIME_ONLINE", "TRANSFER" -> "Transfer";
            case "EWALLET_TOPUP", "EWALLET" -> "E-Wallet";
            case "QRIS" -> "QRIS";
            case "TAPCASH" -> "TapCash Top-up";
            case "VA" -> "Virtual Account";
            case "BILL" -> "Bayar & Beli";
            case "LIFESTYLE" -> "Lifestyle";
            default -> methodCode;
        };
    }

    private List<String> parseAccountIds(String accountIdsParam) {
        if (accountIdsParam == null || accountIdsParam.isBlank() || "ALL".equalsIgnoreCase(accountIdsParam.trim())) {
            return List.of();
        }
        return Arrays.stream(accountIdsParam.split(","))
                .map(String::trim)
                .filter(s -> !s.isEmpty() && !"ALL".equalsIgnoreCase(s))
                .toList();
    }
}
