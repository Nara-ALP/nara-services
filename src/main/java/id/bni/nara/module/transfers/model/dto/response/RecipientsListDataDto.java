package id.bni.nara.module.transfers.model.dto.response;

import java.util.List;

public record RecipientsListDataDto(
        int savedLimit,
        int savedCount,
        List<RecipientItemDto> items
) {
}
