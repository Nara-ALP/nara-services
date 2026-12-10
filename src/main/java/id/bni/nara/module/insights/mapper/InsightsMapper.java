package id.bni.nara.module.insights.mapper;

import id.bni.nara.common.util.CategoryMetaCatalog;
import id.bni.nara.common.util.WibTimeUtil;
import id.bni.nara.module.insights.model.constants.InsightHighlightCatalogEnum;
import id.bni.nara.module.insights.model.constants.RecapTypeEnum;
import id.bni.nara.module.insights.model.constants.TransactionMethodLabelEnum;
import id.bni.nara.module.insights.model.dto.RecapSettingsDto;
import id.bni.nara.module.insights.model.dto.response.CategoryTransactionItemDto;
import id.bni.nara.module.insights.model.dto.response.FinancialRecapCategoryDto;
import id.bni.nara.module.insights.model.dto.response.InsightHighlightDataDto;
import id.bni.nara.module.insights.model.entity.RecapSetting;
import id.bni.nara.module.insights.repository.InsightsTransactionRepository.CategoryTotal;
import id.bni.nara.module.insights.repository.InsightsTransactionRepository.TransactionRow;
import org.springframework.stereotype.Component;

import java.time.OffsetDateTime;

@Component
public class InsightsMapper {

    public InsightHighlightDataDto toHighlightDto(
            InsightHighlightCatalogEnum highlight, OffsetDateTime publishedAt, String userFeedback
    ) {
        return new InsightHighlightDataDto(
                highlight.getId(),
                WibTimeUtil.formatShortDate(publishedAt),
                highlight.getTitle(),
                highlight.getShortDescription(),
                highlight.getFullContent(),
                highlight.getImageUrl(),
                highlight.getCtaLabel(),
                highlight.getCtaTarget(),
                userFeedback
        );
    }

    /** {@code denominator} is the total of the active recap type; percentage is rounded to one decimal. */
    public FinancialRecapCategoryDto toRecapCategoryDto(CategoryTotal row, long denominator) {
        CategoryMetaCatalog.CategoryMeta meta = CategoryMetaCatalog.get(row.categoryCode());
        double pct = denominator > 0 ? Math.round((row.amount() * 1000.0) / denominator) / 10.0 : 0.0;
        return new FinancialRecapCategoryDto(
                row.categoryCode(),
                meta.name(),
                row.amount(),
                pct,
                row.transactionCount(),
                meta.color(),
                meta.iconKey()
        );
    }

    public CategoryTransactionItemDto toCategoryTransactionItemDto(
            TransactionRow row, CategoryMetaCatalog.CategoryMeta meta
    ) {
        return new CategoryTransactionItemDto(
                "tx_" + row.ledgerEntryId(),
                row.accountId(),
                row.periodYm(),
                WibTimeUtil.toIsoWib(row.createdAt()),
                WibTimeUtil.formatShortDate(row.createdAt()),
                RecapTypeEnum.fromEntryType(row.entryType()).name(),
                meta.code(),
                meta.name(),
                row.description() != null ? row.description() : "Transaksi",
                row.merchantName() != null ? row.merchantName() : "-",
                TransactionMethodLabelEnum.labelOf(row.methodCode()),
                row.status(),
                row.amount()
        );
    }

    public RecapSettingsDto toRecapSettingsDto(RecapSetting entity) {
        return new RecapSettingsDto(
                entity.getStartDayOfMonth(),
                entity.isWeeklyHighlightEnabled(),
                entity.isMonthlyHighlightEnabled()
        );
    }

    public void applyRecapSettings(RecapSettingsDto request, RecapSetting entity) {
        entity.setStartDayOfMonth(request.startDayOfMonth());
        entity.setWeeklyHighlightNotif(request.weeklyHighlightEnabled() ? 1 : 0);
        entity.setMonthlyHighlightNotif(request.monthlyHighlightEnabled() ? 1 : 0);
    }
}
