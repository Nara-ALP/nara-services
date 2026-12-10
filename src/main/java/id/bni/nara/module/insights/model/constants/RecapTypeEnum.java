package id.bni.nara.module.insights.model.constants;

import lombok.Getter;

/** Recap type shown to the customer, mapped to the ledger entry type in v_all_transactions. */
@Getter
public enum RecapTypeEnum {

    INCOME("CREDIT"),
    EXPENSE("DEBIT");

    private final String entryType;

    RecapTypeEnum(String entryType) {
        this.entryType = entryType;
    }

    /** Anything other than INCOME (case-insensitive) falls back to EXPENSE, as before. */
    public static RecapTypeEnum from(String value) {
        return INCOME.name().equalsIgnoreCase(value) ? INCOME : EXPENSE;
    }

    public static RecapTypeEnum fromEntryType(String entryType) {
        return INCOME.entryType.equals(entryType) ? INCOME : EXPENSE;
    }
}
