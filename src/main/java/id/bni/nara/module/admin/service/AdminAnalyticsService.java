package id.bni.nara.module.admin.service;

import id.bni.nara.common.util.WibTimeUtil;
import id.bni.nara.module.accounts.repository.EwalletProviderRepository;
import id.bni.nara.module.admin.model.constants.AdminAnalyticsPeriodEnum;
import id.bni.nara.module.admin.model.dto.response.ActiveInactiveCountDto;
import id.bni.nara.module.admin.model.dto.response.AdminOverviewDto;
import id.bni.nara.module.admin.model.dto.response.AiRoutingMetricsDto;
import id.bni.nara.module.admin.model.dto.response.CategoryAmountDto;
import id.bni.nara.module.admin.model.dto.response.CategoryVolumeDto;
import id.bni.nara.module.admin.model.dto.response.LockedAccountsDto;
import id.bni.nara.module.admin.model.dto.response.MasterDataCountDto;
import id.bni.nara.module.admin.model.dto.response.QuestOverviewDto;
import id.bni.nara.module.admin.model.dto.response.TierBreakdownDto;
import id.bni.nara.module.admin.repository.AdminAnalyticsRepository;
import id.bni.nara.module.assistant.model.constants.AssistantRoutingTierEnum;
import id.bni.nara.module.gamification.repository.BadgeDefinitionRepository;
import id.bni.nara.module.gamification.repository.QuestTemplateRepository;
import id.bni.nara.module.transfers.repository.BankRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.function.ToLongFunction;

/**
 * Focused service for Web Admin dashboard overview and AI routing metrics (extracted from AdminService per SRP).
 */
@Service
@RequiredArgsConstructor
public class AdminAnalyticsService {

    private final AdminAnalyticsRepository adminAnalyticsRepository;
    private final BankRepository bankRepository;
    private final EwalletProviderRepository ewalletProviderRepository;
    private final BadgeDefinitionRepository badgeDefinitionRepository;
    private final QuestTemplateRepository questTemplateRepository;

    @Transactional(readOnly = true)
    public AdminOverviewDto getOverview() {
        return getOverview(null);
    }

    @Transactional(readOnly = true)
    public AdminOverviewDto getOverview(AdminAnalyticsPeriodEnum period) {
        Map<String, Object> userStats = adminAnalyticsRepository.findUserStatusTotals();
        Map<String, Object> txStats = adminAnalyticsRepository.findAllTransactionTotals();
        Integer totalQuests = adminAnalyticsRepository.countAllUserQuests();
        Integer claimedQuests = adminAnalyticsRepository.countClaimedUserQuests();
        List<CategoryVolumeDto> topCats = adminAnalyticsRepository.findTopDebitCategories();

        OffsetDateTime now = WibTimeUtil.nowWib();
        OffsetDateTime windowStart = period != null ? period.windowStart(now) : null;

        Integer totalCustomers = adminAnalyticsRepository.countCustomers();
        Double customerGrowthPct = null;
        if (windowStart != null) {
            Integer newCustomers = adminAnalyticsRepository.countCustomersCreatedSince(windowStart);
            int before = nz(totalCustomers) - nz(newCustomers);
            customerGrowthPct = before > 0
                    ? Math.round(nz(newCustomers) * 1000.0 / before) / 10.0
                    : (nz(newCustomers) > 0 ? 100.0 : 0.0);
        }

        Map<String, Object> locked = adminAnalyticsRepository.findLockedCustomerCounts();
        Map<String, Object> periodTx = adminAnalyticsRepository.findTransactionTotalsInWindow(windowStart);
        List<CategoryAmountDto> volumeByCategory = adminAnalyticsRepository.findDebitVolumeByCategoryInWindow(windowStart);

        Integer activeUserQuests = adminAnalyticsRepository.countActiveUserQuests();
        Integer claimedInWindow = windowStart != null
                ? adminAnalyticsRepository.countClaimedUserQuestsSince(windowStart)
                : claimedQuests;
        Map<String, Object> templates = adminAnalyticsRepository.findQuestTemplateCounts();

        OffsetDateTime startOfToday = AdminAnalyticsPeriodEnum.TODAY.windowStart(now);
        Integer newCatalogItemsToday = adminAnalyticsRepository.countNewCatalogItemsSince(startOfToday);

        return new AdminOverviewDto(
                ((Number) userStats.get("TOTAL_CNT")).intValue(),
                ((Number) userStats.get("ACTIVE_CNT")).intValue(),
                ((Number) userStats.get("LOCKED_CNT")).intValue(),
                ((Number) txStats.get("CNT")).intValue(),
                ((Number) txStats.get("VOL")).longValue(),
                nz(totalQuests),
                nz(claimedQuests),
                topCats,
                period != null ? period.name() : null,
                nz(totalCustomers),
                customerGrowthPct,
                new LockedAccountsDto(
                        ((Number) locked.get("ANY_CNT")).intValue(),
                        ((Number) locked.get("PIN_CNT")).intValue(),
                        ((Number) locked.get("ACC_CNT")).intValue()
                ),
                ((Number) periodTx.get("VOL")).longValue(),
                ((Number) periodTx.get("CNT")).intValue(),
                new QuestOverviewDto(
                        nz(activeUserQuests),
                        nz(claimedInWindow),
                        ((Number) templates.get("ACTIVE_CNT")).intValue(),
                        ((Number) templates.get("UNPUBLISHED_CNT")).intValue()
                ),
                volumeByCategory,
                new MasterDataCountDto(
                        activeInactive(bankRepository::countByIsActive),
                        activeInactive(ewalletProviderRepository::countByIsActive),
                        activeInactive(badgeDefinitionRepository::countByIsActive),
                        activeInactive(questTemplateRepository::countByIsActive)
                ),
                nz(newCatalogItemsToday)
        );
    }

    @Transactional(readOnly = true)
    public AiRoutingMetricsDto getAiMetrics() {
        return getAiMetrics(null);
    }

    @Transactional(readOnly = true)
    public AiRoutingMetricsDto getAiMetrics(AdminAnalyticsPeriodEnum period) {
        OffsetDateTime windowStart = period != null ? period.windowStart(WibTimeUtil.nowWib()) : null;
        List<Map<String, Object>> rows = adminAnalyticsRepository.findAiRoutingTierStats(windowStart);

        int total = rows.stream().mapToInt(r -> ((Number) r.get("CNT")).intValue()).sum();
        int tier0Count = rows.stream()
                .filter(r -> AssistantRoutingTierEnum.TIER_0_GATEWAY.name().equals(String.valueOf(r.get("ROUTING_TIER"))))
                .mapToInt(r -> ((Number) r.get("CNT")).intValue())
                .sum();

        List<TierBreakdownDto> tiers = rows.stream().map(r -> {
            int cnt = ((Number) r.get("CNT")).intValue();
            double avgMs = Math.round(((Number) r.get("AVG_MS")).doubleValue() * 10.0) / 10.0;
            double share = total > 0 ? Math.round((cnt * 1000.0) / total) / 10.0 : 0.0;
            return new TierBreakdownDto(String.valueOf(r.get("ROUTING_TIER")), cnt, avgMs, share);
        }).toList();

        double savingsPct = total > 0 ? Math.round((tier0Count * 1000.0) / total) / 10.0 : 100.0;
        return new AiRoutingMetricsDto(total, savingsPct, tiers, period != null ? period.name() : null);
    }

    private static ActiveInactiveCountDto activeInactive(ToLongFunction<Integer> countByIsActive) {
        return new ActiveInactiveCountDto(
                (int) countByIsActive.applyAsLong(1),
                (int) countByIsActive.applyAsLong(0)
        );
    }

    private static int nz(Integer value) {
        return value != null ? value : 0;
    }
}
