package id.bni.nara.module.transactions.service;

import id.bni.nara.common.util.WibTimeUtil;
import id.bni.nara.module.accounts.repository.AccountRepository;
import id.bni.nara.module.insights.model.constants.TransactionMethodLabelEnum;
import id.bni.nara.module.transactions.model.dto.response.FundingSourceItemDto;
import id.bni.nara.module.transactions.model.dto.response.TransactionHistoryDataDto;
import id.bni.nara.module.transactions.model.dto.response.TransactionHistoryItemDto;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

@Service
public class TransactionsService {

    private final JdbcTemplate jdbcTemplate;
    private final AccountRepository accountRepository;

    public TransactionsService(JdbcTemplate jdbcTemplate, AccountRepository accountRepository) {
        this.jdbcTemplate = jdbcTemplate;
        this.accountRepository = accountRepository;
    }

    @Transactional(readOnly = true)
    public TransactionHistoryDataDto getHistory(
            String userId,
            String month,
            String sourceIdsParam,
            String periodPreset,
            String startDate,
            String endDate,
            String methodsParam,
            String statusesParam
    ) {
        StringBuilder sql = new StringBuilder("""
                SELECT e.id AS ledger_entry_id, e.account_id, e.entry_type, e.entry_code,
                       e.merchant_name, e.description, e.amount, e.status, e.created_at,
                       COALESCE(
                           t.method_code,
                           CASE WHEN e.ewallet_topup_id IS NOT NULL THEN 'EWALLET_TOPUP' ELSE e.entry_code END
                       ) AS method_code
                FROM ACCOUNT_LEDGER_ENTRIES e
                JOIN ACCOUNTS a ON a.id = e.account_id
                LEFT JOIN TRANSFERS t ON t.id = e.transfer_id
                WHERE a.user_id = ?
                """);
        List<Object> params = new ArrayList<>();
        params.add(userId);

        List<String> sourceIds = splitCsv(sourceIdsParam);
        if (!sourceIds.isEmpty()) {
            sql.append(" AND e.account_id IN (")
                    .append(String.join(",", Collections.nCopies(sourceIds.size(), "?")))
                    .append(") ");
            params.addAll(sourceIds);
        }

        List<String> statuses = splitCsv(statusesParam);
        if (!statuses.isEmpty()) {
            sql.append(" AND e.status IN (")
                    .append(String.join(",", Collections.nCopies(statuses.size(), "?")))
                    .append(") ");
            params.addAll(statuses.stream().map(String::toUpperCase).toList());
        }

        OffsetDateTime now = WibTimeUtil.nowWib();
        if (periodPreset != null && !periodPreset.isBlank()) {
            switch (periodPreset.toUpperCase()) {
                case "TODAY" -> {
                    OffsetDateTime start = now.toLocalDate().atStartOfDay(WibTimeUtil.WIB_ZONE).toOffsetDateTime();
                    sql.append(" AND e.created_at >= ? ");
                    params.add(Timestamp.from(start.toInstant()));
                }
                case "LAST_7_DAYS" -> {
                    sql.append(" AND e.created_at >= ? ");
                    params.add(Timestamp.from(now.minusDays(7).toInstant()));
                }
                case "LAST_30_DAYS" -> {
                    sql.append(" AND e.created_at >= ? ");
                    params.add(Timestamp.from(now.minusDays(30).toInstant()));
                }
                case "LAST_3_MONTHS" -> {
                    sql.append(" AND e.created_at >= ? ");
                    params.add(Timestamp.from(now.minusMonths(3).toInstant()));
                }
                case "CUSTOM" -> {
                    if (startDate != null && !startDate.isBlank()) {
                        OffsetDateTime s = LocalDate.parse(startDate.trim()).atStartOfDay(WibTimeUtil.WIB_ZONE).toOffsetDateTime();
                        sql.append(" AND e.created_at >= ? ");
                        params.add(Timestamp.from(s.toInstant()));
                    }
                    if (endDate != null && !endDate.isBlank()) {
                        OffsetDateTime end = LocalDate.parse(endDate.trim()).plusDays(1).atStartOfDay(WibTimeUtil.WIB_ZONE).toOffsetDateTime();
                        sql.append(" AND e.created_at < ? ");
                        params.add(Timestamp.from(end.toInstant()));
                    }
                }
                default -> { }
            }
        } else if (month != null && !month.isBlank()) {
            String normalizedMonth = month.trim();
            YearMonth.parse(normalizedMonth);
            sql.append(" AND TO_CHAR(e.created_at AT TIME ZONE 'Asia/Jakarta', 'YYYY-MM') = ? ");
            params.add(normalizedMonth);
        }

        sql.append(" ORDER BY e.created_at DESC");

        List<String> methodFilter = splitCsv(methodsParam).stream().map(String::toLowerCase).toList();
        List<TransactionHistoryItemDto> allItems = jdbcTemplate.query(
                sql.toString(),
                (rs, rowNum) -> {
                    OffsetDateTime createdAt = rs.getObject("created_at", OffsetDateTime.class);
                    String status = rs.getString("status");
                    String methodLabel = TransactionMethodLabelEnum.labelOf(rs.getString("method_code"));
                    return new TransactionHistoryItemDto(
                            "tx_" + rs.getLong("ledger_entry_id"),
                            rs.getString("account_id"),
                            WibTimeUtil.toIsoWib(createdAt),
                            WibTimeUtil.formatDateGroupLabel(createdAt),
                            rs.getString("description") != null ? rs.getString("description") : "Transaksi",
                            rs.getString("merchant_name") != null ? rs.getString("merchant_name") : "-",
                            methodLabel,
                            status,
                            switch (status) {
                                case "SUCCESS" -> "Berhasil";
                                case "PENDING" -> "Diproses";
                                default -> "Gagal";
                            },
                            "CREDIT".equals(rs.getString("entry_type")) ? "INCOME" : "EXPENSE",
                            rs.getBigDecimal("amount").longValue()
                    );
                },
                params.toArray()
        );

        List<TransactionHistoryItemDto> filteredItems = methodFilter.isEmpty()
                ? allItems
                : allItems.stream()
                .filter(it -> methodFilter.contains(it.methodLabel().toLowerCase()))
                .toList();

        List<FundingSourceItemDto> sources = new ArrayList<>();
        accountRepository.findByUserIdOrderByIsPrimaryDescAccountNumberAsc(userId).forEach(acc ->
                sources.add(new FundingSourceItemDto(
                        acc.getId(), "SAVINGS", acc.getProductName(), acc.getAccountNumber()
                ))
        );

        return new TransactionHistoryDataDto(filteredItems, sources);
    }

    private List<String> splitCsv(String raw) {
        if (raw == null || raw.isBlank()) {
            return List.of();
        }
        return Arrays.stream(raw.split(","))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .toList();
    }
}
