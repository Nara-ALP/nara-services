package id.bni.nara.module.admin.model.constants;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

@Getter
@RequiredArgsConstructor
public enum AdminAuditPolicyEnum {

    DEFAULT_PAGE_SIZE(50),
    MAX_PAGE_SIZE(200);

    private final int value;
}
