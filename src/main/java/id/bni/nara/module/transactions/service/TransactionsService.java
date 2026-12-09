package id.bni.nara.module.transactions.service;

import id.bni.nara.common.api.Pagination;
import id.bni.nara.common.util.WibTimeUtil;
import id.bni.nara.module.accounts.repository.AccountRepository;
import id.bni.nara.module.transactions.mapper.TransactionMapper;
import id.bni.nara.module.transactions.model.constants.LedgerEntryStatusEnum;
import id.bni.nara.module.transactions.model.constants.TransactionDateBoundaryEnum;
import id.bni.nara.module.transactions.model.constants.TransactionDefaultEnum;
import id.bni.nara.module.transactions.model.constants.TransactionErrorDetailKeyEnum;
import id.bni.nara.module.transactions.model.constants.TransactionErrorEnum;
import id.bni.nara.module.transactions.model.constants.TransactionMethodLabelEnum;
import id.bni.nara.module.transactions.model.constants.TransactionPaginationPolicyEnum;
import id.bni.nara.module.transactions.model.constants.TransactionPeriodPresetEnum;
import id.bni.nara.module.transactions.model.dto.internal.TransactionDateRange;
import id.bni.nara.module.transactions.model.dto.internal.TransactionHistoryPageResult;
import id.bni.nara.module.transactions.model.dto.response.FundingSourceItemDto;
import id.bni.nara.module.transactions.model.dto.response.TransactionHistoryDataDto;
import id.bni.nara.module.transactions.model.dto.response.TransactionHistoryItemDto;
import id.bni.nara.module.transactions.repository.AccountLedgerEntryRepository;
import id.bni.nara.module.transactions.repository.projection.TransactionHistoryProjection;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.YearMonth;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

@Slf4j
@Service
@RequiredArgsConstructor
public class TransactionsService {

    private final AccountLedgerEntryRepository accountLedgerEntryRepository;
    private final AccountRepository accountRepository;
    private final TransactionMapper transactionMapper;

    @Transactional(readOnly = true)
    public TransactionHistoryPageResult getTransactionHistory(
            String userId,
            String month,
            String sourceIdsParam,
            String periodPreset,
            String startDate,
            String endDate,
            String methodsParam,
            String statusesParam,
            Integer page,
            Integer size
    ) {
        Pageable pageable = resolvePageable(page, size);
        List<String> sourceIds = parseSourceIds(sourceIdsParam);
        List<String> statuses = parseStatuses(statusesParam);
        List<String> methodCodes = parseMethodCodes(methodsParam);
        TransactionDateRange dateRange = resolveDateRange(month, periodPreset, startDate, endDate);

        boolean filterBySources = !sourceIds.isEmpty();
        boolean filterByStatuses = !statuses.isEmpty();
        boolean filterByMethods = !methodCodes.isEmpty();
        List<String> sentinelList = List.of(TransactionDefaultEnum.EMPTY_FILTER_SENTINEL.getValue());
        OffsetDateTime sentinelTime = TransactionDateBoundaryEnum.SENTINEL_EPOCH.getValue();

        Page<TransactionHistoryProjection> historyPage = accountLedgerEntryRepository.findTransactionHistory(
                userId,
                filterBySources,
                filterBySources ? sourceIds : sentinelList,
                filterByStatuses,
                filterByStatuses ? statuses : sentinelList,
                filterByMethods,
                filterByMethods ? methodCodes : sentinelList,
                dateRange.hasStart(),
                dateRange.hasStart() ? dateRange.startInclusive() : sentinelTime,
                dateRange.hasEnd(),
                dateRange.hasEnd() ? dateRange.endExclusive() : sentinelTime,
                pageable
        );

        List<TransactionHistoryItemDto> items = historyPage.getContent().stream()
                .map(transactionMapper::toTransactionHistoryItemDto)
                .toList();

        List<FundingSourceItemDto> availableSources = accountRepository
                .findByUserIdOrderByIsPrimaryDescAccountNumberAsc(userId)
                .stream()
                .map(transactionMapper::toFundingSourceItemDto)
                .toList();

        log.debug("[Transactions] Loaded {} of {} history items (page={}) and {} funding sources for userId={}",
                items.size(), historyPage.getTotalElements(), pageable.getPageNumber(), availableSources.size(), userId);

        return new TransactionHistoryPageResult(
                new TransactionHistoryDataDto(items, availableSources),
                Pagination.fromPage(historyPage)
        );
    }

    private Pageable resolvePageable(Integer rawPage, Integer rawSize) {
        int resolvedPage = rawPage != null ? rawPage : TransactionPaginationPolicyEnum.DEFAULT_PAGE.getValue();
        int resolvedSize = rawSize != null ? rawSize : TransactionPaginationPolicyEnum.DEFAULT_SIZE.getValue();
        int minSize = TransactionPaginationPolicyEnum.MIN_SIZE.getValue();
        int maxSize = TransactionPaginationPolicyEnum.MAX_SIZE.getValue();

        if (resolvedPage < 0 || resolvedSize < minSize || resolvedSize > maxSize) {
            throw TransactionErrorEnum.INVALID_PAGINATION.toException(Map.of(
                    TransactionErrorDetailKeyEnum.PAGE.getKey(), resolvedPage,
                    TransactionErrorDetailKeyEnum.SIZE.getKey(), resolvedSize
            ));
        }
        return PageRequest.of(resolvedPage, resolvedSize);
    }

    private List<String> parseSourceIds(String rawSourceIds) {
        String allFilter = TransactionDefaultEnum.ALL_FILTER.getValue();
        return splitCsv(rawSourceIds).stream()
                .filter(sourceId -> !allFilter.equalsIgnoreCase(sourceId))
                .toList();
    }

    private List<String> parseStatuses(String rawStatuses) {
        return splitCsv(rawStatuses).stream()
                .map(rawStatus -> LedgerEntryStatusEnum.fromCode(rawStatus)
                        .orElseThrow(() -> TransactionErrorEnum.UNSUPPORTED_TRANSACTION_STATUS.toException(
                                Map.of(TransactionErrorDetailKeyEnum.STATUS.getKey(), rawStatus)))
                        .name())
                .toList();
    }

    private List<String> parseMethodCodes(String rawMethods) {
        return splitCsv(rawMethods).stream()
                .flatMap(token -> TransactionMethodLabelEnum.resolveFilterCodes(token).stream())
                .distinct()
                .toList();
    }

    private TransactionDateRange resolveDateRange(
            String month,
            String periodPreset,
            String startDate,
            String endDate
    ) {
        if (periodPreset != null && !periodPreset.isBlank()) {
            TransactionPeriodPresetEnum preset = TransactionPeriodPresetEnum.fromCode(periodPreset)
                    .orElseThrow(() -> TransactionErrorEnum.UNSUPPORTED_PERIOD_PRESET.toException(
                            Map.of(TransactionErrorDetailKeyEnum.PERIOD_PRESET.getKey(), periodPreset.trim())));
            return resolvePresetDateRange(preset, startDate, endDate);
        }
        if (month != null && !month.isBlank()) {
            YearMonth parsedMonth = YearMonth.parse(month.trim());
            OffsetDateTime startOfMonth = parsedMonth.atDay(1).atStartOfDay(WibTimeUtil.WIB_ZONE).toOffsetDateTime();
            OffsetDateTime startOfNextMonth = parsedMonth.plusMonths(1).atDay(1)
                    .atStartOfDay(WibTimeUtil.WIB_ZONE)
                    .toOffsetDateTime();
            return new TransactionDateRange(startOfMonth, startOfNextMonth);
        }
        return TransactionDateRange.unbounded();
    }

    private TransactionDateRange resolvePresetDateRange(
            TransactionPeriodPresetEnum preset,
            String startDate,
            String endDate
    ) {
        OffsetDateTime now = WibTimeUtil.nowWib();
        return switch (preset) {
            case TODAY -> new TransactionDateRange(
                    now.toLocalDate().atStartOfDay(WibTimeUtil.WIB_ZONE).toOffsetDateTime(),
                    null
            );
            case LAST_7_DAYS -> new TransactionDateRange(now.minusDays(7), null);
            case LAST_30_DAYS -> new TransactionDateRange(now.minusDays(30), null);
            case LAST_3_MONTHS -> new TransactionDateRange(now.minusMonths(3), null);
            case CUSTOM -> resolveCustomDateRange(startDate, endDate);
        };
    }

    private TransactionDateRange resolveCustomDateRange(String rawStartDate, String rawEndDate) {
        LocalDate parsedStart = rawStartDate != null && !rawStartDate.isBlank()
                ? LocalDate.parse(rawStartDate.trim())
                : null;
        LocalDate parsedEnd = rawEndDate != null && !rawEndDate.isBlank()
                ? LocalDate.parse(rawEndDate.trim())
                : null;

        if (parsedStart != null && parsedEnd != null && parsedStart.isAfter(parsedEnd)) {
            throw TransactionErrorEnum.INVALID_DATE_RANGE.toException(Map.of(
                    TransactionErrorDetailKeyEnum.START_DATE.getKey(), parsedStart.toString(),
                    TransactionErrorDetailKeyEnum.END_DATE.getKey(), parsedEnd.toString()
            ));
        }

        OffsetDateTime startInclusive = parsedStart != null
                ? parsedStart.atStartOfDay(WibTimeUtil.WIB_ZONE).toOffsetDateTime()
                : null;
        OffsetDateTime endExclusive = parsedEnd != null
                ? parsedEnd.plusDays(1).atStartOfDay(WibTimeUtil.WIB_ZONE).toOffsetDateTime()
                : null;
        return new TransactionDateRange(startInclusive, endExclusive);
    }

    private List<String> splitCsv(String rawValue) {
        if (rawValue == null || rawValue.isBlank()) {
            return List.of();
        }
        return Arrays.stream(rawValue.split(TransactionDefaultEnum.CSV_DELIMITER.getValue()))
                .map(String::trim)
                .filter(token -> !token.isEmpty())
                .toList();
    }
}
