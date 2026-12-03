package id.bni.nara.module.insights.model.dto.response;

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
