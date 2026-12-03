package id.bni.nara.module.transfers.model.dto.response;

import java.util.List;

public record TransferInquiryDataDto(
        String inquiryToken,
        String expiresAt,
        InquiryRecipientDto recipient,
        List<TransferMethodOptionDto> availableMethods,
        List<TransferPurposeOptionDto> purposes
) {
}
