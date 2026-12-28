package id.bni.nara.module.insights.service;

import id.bni.nara.common.util.CategoryMetaCatalog;
import id.bni.nara.common.util.WibTimeUtil;
import id.bni.nara.module.insights.mapper.InsightsMapper;
import id.bni.nara.module.insights.model.constants.InsightHighlightCatalogEnum;
import id.bni.nara.module.insights.model.constants.RecapTypeEnum;
import id.bni.nara.module.insights.model.dto.RecapSettingsDto;
import id.bni.nara.module.insights.model.dto.response.CategoryTransactionItemDto;
import id.bni.nara.module.insights.model.dto.response.CategoryTransactionsDataDto;
import id.bni.nara.module.insights.model.dto.response.FinancialRecapCategoryDto;
import id.bni.nara.module.insights.model.dto.response.FinancialRecapDataDto;
import id.bni.nara.module.insights.model.dto.response.InsightFeedbackDataDto;
import id.bni.nara.module.insights.model.dto.response.InsightHighlightDataDto;
import id.bni.nara.module.insights.model.entity.RecapSetting;
import id.bni.nara.module.insights.repository.InsightsTransactionRepository;
import id.bni.nara.module.insights.repository.InsightsTransactionRepository.EntryTypeTotal;
import id.bni.nara.module.insights.repository.RecapSettingRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.sql.Timestamp;
import java.time.OffsetDateTime;
import java.time.YearMonth;
import java.util.*;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

@Slf4j
@Service
@RequiredArgsConstructor
public class InsightsService {

    private static final String ALL_ACCOUNTS = "ALL";
    private static final int MAX_FEEDBACK_ENTRIES = 5_000;

    private final InsightsTransactionRepository transactionRepository;
    private final RecapSettingRepository recapSettingRepository;
    private final InsightsMapper insightsMapper;

    /** Highlight feedback is not persisted (no table in the schema); kept in memory per "userId:highlightId". */
    private final Map<String, String> highlightFeedbackStore = new ConcurrentHashMap<>();

    public InsightHighlightDataDto getHighlight(String userId) {
        InsightHighlightCatalogEnum highlight = InsightHighlightCatalogEnum.ACTIVE;
        return insightsMapper.toHighlightDto(
                highlight,
                WibTimeUtil.nowWib(),
                highlightFeedbackStore.get(feedbackKey(userId, highlight.getId()))
        );
    }

    public InsightFeedbackDataDto submitFeedback(String userId, String highlightId, String feedback) {
        String key = feedbackKey(userId, highlightId);
        if (highlightFeedbackStore.size() >= MAX_FEEDBACK_ENTRIES && !highlightFeedbackStore.containsKey(key)) {
            highlightFeedbackStore.clear();
        }
        highlightFeedbackStore.put(key, feedback);
        return new InsightFeedbackDataDto(highlightId, feedback);
    }

    @Transactional(readOnly = true)
    public FinancialRecapDataDto getFinancialRecap(String userId, String period, String accountIdsParam, String typeParam) {
        String resolvedPeriod = resolvePeriod(period);
        RecapTypeEnum activeType = RecapTypeEnum.from(typeParam);
        List<String> accountIds = parseAccountIds(accountIdsParam);

        long totalIncome = 0L;
        long totalExpense = 0L;
        for (EntryTypeTotal total : transactionRepository.sumByEntryType(userId, resolvedPeriod, accountIds)) {
            if (RecapTypeEnum.INCOME.getEntryType().equals(total.entryType())) totalIncome = total.amount();
            else if (RecapTypeEnum.EXPENSE.getEntryType().equals(total.entryType())) totalExpense = total.amount();
        }

        long denominator = activeType == RecapTypeEnum.INCOME ? totalIncome : totalExpense;
        List<FinancialRecapCategoryDto> categories = transactionRepository
                .sumByCategory(userId, resolvedPeriod, accountIds, activeType.getEntryType())
                .stream()
                .map(row -> insightsMapper.toRecapCategoryDto(row, denominator))
                .toList();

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
                activeType.name(),
                categories
        );
    }

    @Transactional(readOnly = true)
    public CategoryTransactionsDataDto getCategoryTransactions(
            String userId, String categoryCode, String period, String accountIdsParam, String typeParam
    ) {
        String resolvedPeriod = resolvePeriod(period);
        RecapTypeEnum type = RecapTypeEnum.from(typeParam);
        String normalizedCode = categoryCode.trim().toUpperCase();
        List<String> accountIds = parseAccountIds(accountIdsParam);

        CategoryMetaCatalog.CategoryMeta meta = CategoryMetaCatalog.get(normalizedCode);
        List<CategoryTransactionItemDto> items = transactionRepository
                .findByCategory(userId, resolvedPeriod, accountIds, normalizedCode, type.getEntryType())
                .stream()
                .map(row -> insightsMapper.toCategoryTransactionItemDto(row, meta))
                .toList();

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

    /** Customers without a saved row get the defaults (start day 1, both notifications on). */
    @Transactional(readOnly = true)
    public RecapSettingsDto getRecapSettings(String userId) {
        RecapSetting setting = recapSettingRepository.findById(userId)
                .orElseGet(() -> new RecapSetting(userId));
        return insightsMapper.toRecapSettingsDto(setting);
    }

    @Transactional
    public RecapSettingsDto updateRecapSettings(String userId, RecapSettingsDto request) {
        RecapSetting setting = recapSettingRepository.findById(userId)
                .orElseGet(() -> new RecapSetting(userId));
        insightsMapper.applyRecapSettings(request, setting);
        setting.setUpdatedAt(WibTimeUtil.nowWib());
        return insightsMapper.toRecapSettingsDto(recapSettingRepository.save(setting));
    }

    private static String feedbackKey(String userId, String highlightId) {
        return userId + ":" + highlightId;
    }

    private static String resolvePeriod(String period) {
        String resolved = (period == null || period.isBlank()) ? WibTimeUtil.currentPeriodYm() : period.trim();
        // Reject malformed periods ("2026-99") before any query, same as WrappedService.
        YearMonth.parse(resolved);
        return resolved;
    }

    private static List<String> parseAccountIds(String accountIdsParam) {
        if (accountIdsParam == null || accountIdsParam.isBlank() || ALL_ACCOUNTS.equalsIgnoreCase(accountIdsParam.trim())) {
            return List.of();
        }
        return Arrays.stream(accountIdsParam.split(","))
                .map(String::trim)
                .filter(s -> !s.isEmpty() && !ALL_ACCOUNTS.equalsIgnoreCase(s))
                .toList();
    }
}
