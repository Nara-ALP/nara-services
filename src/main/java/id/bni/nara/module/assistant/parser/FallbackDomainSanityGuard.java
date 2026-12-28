package id.bni.nara.module.assistant.parser;

import id.bni.nara.module.assistant.parser.Tier0IndonesianParser.ParsedAction;

import java.util.regex.Pattern;

/**
 * Defense-in-depth domain sanity signals for Tier-1/Tier-2 fallback predictions when Tier-0 found no action.
 * Prevents spurious ONNX intensifier activations (e.g. "parah banget lu", "apasi gajelas") from triggering
 * financial anomaly or quest cards on completely unrelated text.
 */
public final class FallbackDomainSanityGuard {

    private static final Pattern ANOMALY_DOMAIN_SIGNAL = Pattern.compile(
            "(?i)\\b(?:uang|duit\\w*|saldo\\w*|gaji\\w*|dompet\\w*|tabungan|rekening|pengeluaran\\w*|pemasukan\\w*"
                    + "|belanja\\w*|jajan\\w*|makan\\w*|minum\\w*|kopi|ngopi|transaksi|mutasi|biaya|tagihan|bayar\\w*"
                    + "|boros\\w*|bengkak|boncos|tekor|hedon|khilaf|hemat|mahal\\w*|tipis|terkuras|kuras|melayang|habis|abis|ludes|bocor\\w*"
                    + "|gaya\\s+hidup|keuangan|kas|naik\\w*|lonjak\\w*|anomali|spend\\w*|expense\\w*|budget)\\b"
    );

    private static final Pattern QUEST_DOMAIN_SIGNAL = Pattern.compile(
            "(?i)\\b(?:quest|misi\\w*|tantangan|challenge\\w*|progres\\w*|progress|xp|level|lv\\.?\\s*\\d*"
                    + "|badge\\w*|lencana|voucher\\w*|kupon|diskon|reward\\w*|hadiah|poin|point\\w*|streak|target"
                    + "|pencapaian|achievement|stempel|stamp|klaim|claim|rpg|wrapped|sahabat|profil|tuntas|selesai\\w*)\\b"
    );

    private FallbackDomainSanityGuard() {
    }

    public static boolean hasExpectedSignal(ParsedAction action, String message) {
        if (message == null || message.isBlank()) {
            return false;
        }
        return switch (action) {
            case SPENDING_ANOMALY -> ANOMALY_DOMAIN_SIGNAL.matcher(message).find();
            case QUEST_PROGRESS -> QUEST_DOMAIN_SIGNAL.matcher(message).find();
            default -> true;
        };
    }
}
