package id.bni.nara.module.admin.model.dto.response;

public record EwalletProviderAdminDto(
        String providerCode, String providerName, long adminFee, long minTopupAmount, long maxTopupAmount,
        String aliasesCsv, String brandColor, boolean isActive, int linkedAccountCount,
        String createdAt, String updatedAt
) {}
