package id.bni.nara.module.transactions.model.constants;

public enum TransactionDirectionEnum {
    INCOME,
    EXPENSE;

    public static TransactionDirectionEnum fromEntryType(String entryType) {
        return LedgerEntryTypeEnum.CREDIT.name().equalsIgnoreCase(entryType)
                ? INCOME
                : EXPENSE;
    }
}
