package id.bni.nara.module.transfers.model.dto.response;

import java.math.BigDecimal;

public record TransferMethodOptionDto(
        String code,
        String label,
        BigDecimal adminFee
) {
}
