package id.bni.nara.module.assistant.model.dto.response;

import com.fasterxml.jackson.annotation.JsonInclude;
import id.bni.nara.module.accounts.model.dto.response.AccountItemDto;
import id.bni.nara.module.transfers.model.dto.response.TransferInquiryDataDto;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record AssistantTransferPayload(
        String kind,
        TransferInquiryDataDto inquiry,
        AccountItemDto sourceAccount,
        long amount,
        long adminFee,
        boolean isExtremeAmount,
        String extremeWarningText
) implements AssistantPayload {}
