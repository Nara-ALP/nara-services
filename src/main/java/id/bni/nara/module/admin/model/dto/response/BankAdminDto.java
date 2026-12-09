package id.bni.nara.module.admin.model.dto.response;

public record BankAdminDto(
        String bankCode, String bankName, String shortName, String bicCode,
        boolean supportsBiFast, boolean supportsOnline, boolean isActive, boolean isHomeBank,
        String createdAt, String updatedAt
) {}
