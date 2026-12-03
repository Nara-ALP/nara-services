package id.bni.nara.module.transfers.model.dto.response;

public record TransferMethodOptionDto(
        String code,
        String label,
        long adminFee
) {
}
