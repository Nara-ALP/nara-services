package id.bni.nara.module.gamification.model.dto.response;

public record VoucherItemDto(
        String id,
        String title,
        String merchantScope,
        long discountAmount,
        String expiryLabel,
        String status
) {
}
