package id.bni.nara.module.accounts.model.dto.response;

public record GrowthProductItemDto(
        String code,
        String eyebrow,
        String name,
        String partnerName,
        String badge,
        String description,
        boolean isAvailable,
        String unavailableTitle,
        String unavailableMessage
) {
}
