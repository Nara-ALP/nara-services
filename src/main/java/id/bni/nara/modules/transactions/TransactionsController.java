package id.bni.nara.modules.transactions;

import id.bni.nara.common.api.ApiResponse;
import id.bni.nara.common.security.AuthPrincipal;
import id.bni.nara.common.util.WibTimeUtil;
import id.bni.nara.modules.accounts.AccountRepository;
import id.bni.nara.modules.insights.InsightsService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.*;

@RestController
@RequestMapping("/api/v1/transactions")
@Tag(name = "Transaction History (Bukti Transaksi)", description = "Riwayat mutasi terfilter multi-dimensi")
public class TransactionsController {

    private final TransactionsService transactionsService;

    public TransactionsController(TransactionsService transactionsService) {
        this.transactionsService = transactionsService;
    }

    @GetMapping("/history")
    @Operation(summary = "Daftar Bukti Transaksi dengan filter periode, sumber dana, metode, dan status")
    public ApiResponse<TransactionsDtos.TransactionHistoryDataDto> getHistory(
            @AuthenticationPrincipal AuthPrincipal principal,
            @RequestParam(required = false) String month,
            @RequestParam(required = false) String sourceIds,
            @RequestParam(required = false) String periodPreset,
            @RequestParam(required = false) String startDate,
            @RequestParam(required = false) String endDate,
            @RequestParam(required = false) String methods,
            @RequestParam(required = false) String statuses
    ) {
        return ApiResponse.ok(transactionsService.getHistory(
                principal.userId(), month, sourceIds, periodPreset, startDate, endDate, methods, statuses
        ));
    }
}

final class TransactionsDtos {
    private TransactionsDtos() {}

    public record FundingSourceItemDto(
            String id,
            String group,
            String productName,
            String displayNumber
    ) {}

    public record TransactionHistoryItemDto(
            String id,
            String accountId,
            String date,
            String dateGroupLabel,
            String title,
            String subtitle,
            String methodLabel,
            String status,
            String statusLabel,
            String type,
            long amount
    ) {}

    public record TransactionHistoryDataDto(
            List<TransactionHistoryItemDto> items,
            List<FundingSourceItemDto> availableSources
    ) {}
}

@Service
class TransactionsService {

    private final JdbcTemplate jdbcTemplate;
    private final AccountRepository accountRepository;

    TransactionsService(JdbcTemplate jdbcTemplate, AccountRepository accountRepository) {
        this.jdbcTemplate = jdbcTemplate;
        this.accountRepository = accountRepository;
    }

    @Transactional(readOnly = true)
    public TransactionsDtos.TransactionHistoryDataDto getHistory(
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
            sql.append(" AND TO_CHAR(e.created_at AT TIME ZONE 'Asia/Jakarta', 'YYYY-MM') = ? ");
            params.add(month.trim());
        }

        sql.append(" ORDER BY e.created_at DESC");

        List<String> methodFilter = splitCsv(methodsParam).stream().map(String::toLowerCase).toList();
        List<TransactionsDtos.TransactionHistoryItemDto> allItems = jdbcTemplate.query(
                sql.toString(),
                (rs, rowNum) -> {
                    OffsetDateTime createdAt = rs.getObject("created_at", OffsetDateTime.class);
                    String status = rs.getString("status");
                    String methodLabel = InsightsService.mapMethodLabel(rs.getString("method_code"));
                    return new TransactionsDtos.TransactionHistoryItemDto(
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

        List<TransactionsDtos.TransactionHistoryItemDto> filteredItems = methodFilter.isEmpty()
                ? allItems
                : allItems.stream()
                .filter(it -> methodFilter.contains(it.methodLabel().toLowerCase()))
                .toList();

        List<TransactionsDtos.FundingSourceItemDto> sources = new ArrayList<>();
        accountRepository.findByUserIdOrderByIsPrimaryDescAccountNumberAsc(userId).forEach(acc ->
                sources.add(new TransactionsDtos.FundingSourceItemDto(
                        acc.getId(), "SAVINGS", acc.getProductName(), acc.getAccountNumber()
                ))
        );

        return new TransactionsDtos.TransactionHistoryDataDto(filteredItems, sources);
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
