package id.bni.nara.module.accounts.model.dto.response;

public record PromoItemDto(
        String id,
        String periodLabel,
        String title,
        String subtitle,
        String tag,
        String imageUrl,
        String bgColor
) {
}
