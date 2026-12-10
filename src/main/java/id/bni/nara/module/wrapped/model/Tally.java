package id.bni.nara.module.wrapped.model;

import lombok.Getter;

/**
 * Running sum + count for one group (category / merchant / partner) while computing Wrapped.
 * {@code label} holds extra info fixed by the first transaction seen: a merchant's category code or a partner's bank.
 */
@Getter
public final class Tally {

    private final String label;
    private long sum;
    private int count;

    public Tally(String label) {
        this.label = label;
    }

    public void add(long amount) {
        sum += amount;
        count++;
    }
}
