package id.bni.nara.module.admin.model.dto.response;

/** total = distinct users that are PIN-locked and/or have account status LOCKED. */
public record LockedAccountsDto(int total, int pinLocked, int accountLocked) {}
