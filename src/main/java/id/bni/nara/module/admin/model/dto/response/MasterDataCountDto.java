package id.bni.nara.module.admin.model.dto.response;

public record MasterDataCountDto(
        ActiveInactiveCountDto banks, ActiveInactiveCountDto ewallets,
        ActiveInactiveCountDto badges, ActiveInactiveCountDto quests
) {}
