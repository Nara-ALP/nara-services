package id.bni.nara.module.auth.model.dto.response;

public record UserProfileDto(
        String id,
        String fullName,
        String displayName,
        String initials,
        int poin,
        String role
) {
}
