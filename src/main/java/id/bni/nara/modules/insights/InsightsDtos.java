package id.bni.nara.modules.insights;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

import java.util.List;

public final class InsightsDtos {

    private InsightsDtos() {
    }

    public record InsightHighlightDataDto(
            String id,
            String publishedDate,
            String title,
            String shortDescription,
            String fullContent,
            String imageUrl,
            String ctaLabel,
            String ctaTarget,
            String userFeedback
    ) {
    }

    public record InsightFeedbackRequest(
            @NotBlank(message = "Feedback wajib diisi.")
            @Pattern(regexp = "LIKE|DISLIKE", message = "Feedback harus LIKE atau DISLIKE.")
            String feedback
    ) {
    }

    public record InsightFeedbackDataDto(
            String id,
            String userFeedback
    ) {
    }

    public record FinancialRecapCategoryDto(
            String code,
            String name,
            long amount,
            double percentage,
            int transactionCount,
            String color,
            String iconKey
    ) {
    }

    public record FinancialRecapDataDto(
            String period,
            String periodLabel,
            String accountFilterLabel,
            long totalIncome,
            long totalExpense,
            long netDifference,
            String activeType,
            List<FinancialRecapCategoryDto> categories
    ) {
    }

    public record CategoryTransactionItemDto(
            String id,
            String accountId,
            String period,
            String date,
            String dateLabel,
            String type,
            String categoryCode,
            String categoryName,
            String title,
            String subtitle,
            String methodLabel,
            String status,
            long amount
    ) {
    }

    public record CategoryTransactionsDataDto(
            String categoryCode,
            String categoryName,
            String iconKey,
            String color,
            String periodLabel,
            long totalAmount,
            int transactionCount,
            List<CategoryTransactionItemDto> items
    ) {
    }

    public record RecapSettingsDto(
            @Min(value = 1, message = "Tanggal mulai siklus minimal 1.")
            @Max(value = 28, message = "Tanggal mulai siklus maksimal 28.")
            int startDayOfMonth,
            boolean weeklyHighlightEnabled,
            boolean monthlyHighlightEnabled
    ) {
    }
}
