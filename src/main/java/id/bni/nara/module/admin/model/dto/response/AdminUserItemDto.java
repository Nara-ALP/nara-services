package id.bni.nara.module.admin.model.dto.response;

public record AdminUserItemDto(
        String id, String fullName, String email, String role, String accountStatus,
        String pinLockedUntil, String lastLoginAt, String createdAt
) {}
