package id.bni.nara.module.admin.model.dto.response;

public record TransferMethodAdminDto(
        String methodCode, String methodName, long feeAmount, long minAmount, long maxAmount,
        boolean isActive, String updatedAt
) {}
