package id.bni.nara.common.util;

import java.text.NumberFormat;
import java.util.Locale;

public final class IdrFormatter {

    private static final Locale ID_LOCALE = Locale.forLanguageTag("id-ID");

    private IdrFormatter() {
    }

    public static String formatIdr(long amount) {
        NumberFormat nf = NumberFormat.getIntegerInstance(ID_LOCALE);
        nf.setGroupingUsed(true);
        if (amount < 0) {
            return "-Rp" + nf.format(Math.abs(amount));
        }
        return "Rp" + nf.format(amount);
    }
}
