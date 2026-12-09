package id.bni.nara.module.transfers.model.constants;

public enum TransferInquiryTypeEnum {
    ACCOUNT,
    PROXY;

    public static TransferInquiryTypeEnum from(String raw) {
        return raw != null && PROXY.name().equalsIgnoreCase(raw.trim()) ? PROXY : ACCOUNT;
    }
}
