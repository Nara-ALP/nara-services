package id.bni.nara.module.assistant.parser;

import id.bni.nara.common.util.FuzzyMatchUtil;
import id.bni.nara.common.util.WibTimeUtil;
import org.springframework.stereotype.Component;

import java.time.YearMonth;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Component
public class Tier0IndonesianParser {

    public enum ParsedAction {
        TRANSFER,
        TOPUP_EWALLET,
        MUTATION_QUERY,
        SPENDING_ANOMALY,
        QUEST_PROGRESS,
        SPLIT_BILL,
        RECURRING,
        UNKNOWN
    }

    public record ParsedMutationCriteria(
            String period,
            String periodLabel,
            String categoryCode,
            String categoryLabel,
            String keywordFilter,
            boolean isIncomeQuery
    ) {}

    public record Tier0Result(
            ParsedAction action,
            Long amount,
            String recipientAlias,
            String ewalletProvider,
            String ewalletHint,
            ParsedMutationCriteria mutationCriteria
    ) {}

    private static final Map<String, Long> SPOKEN_DIGITS = Map.of(
            "dua", 2L, "tiga", 3L, "empat", 4L, "lima", 5L,
            "enam", 6L, "tujuh", 7L, "delapan", 8L, "sembilan", 9L
    );

    private static final Pattern SPOKEN_MATCH = Pattern.compile(
            "\\b(dua|tiga|empat|lima|enam|tujuh|delapan|sembilan)\\s+(ratus\\s+ribu|puluh\\s+ribu|juta|ratus)\\b"
    );
    private static final Pattern UNIT_AMOUNT = Pattern.compile(
            "(?:rp\\s*)?(\\d+(?:[.,]\\d+)?)\\s*(rb|ribu|k|jt|juta)\\b"
    );
    private static final Pattern PLAIN_AMOUNT = Pattern.compile(
            "(?:rp\\s*)?(\\d{1,3}(?:\\.\\d{3})+|\\d{4,11})\\b"
    );
    private static final Pattern SPOKEN_CLEANUP = Pattern.compile(
            "\\b(?:setengah\\s+juta|sejuta|seratus\\s+ribu|gopek|cepek|gocap|(?:dua|tiga|empat|lima|enam|tujuh|delapan|sembilan)\\s+(?:ratus\\s+ribu|puluh\\s+ribu|juta|ratus))\\b",
            Pattern.CASE_INSENSITIVE
    );
    private static final Pattern FILLER_WORDS = Pattern.compile(
            "\\b(mau|tolong|coba|dong|ya|yah|aja|deh|sih|nih|dulu|sekarang|sebesar|senilai|nominal|rupiah)\\b",
            Pattern.CASE_INSENSITIVE
    );
    private static final Pattern RECIPIENT_KE = Pattern.compile(
            "(?:transfer|kirim|tf|trf)?\\s*(?:ke|buat|untuk)\\s+([a-zA-Z\\s]{2,30})",
            Pattern.CASE_INSENSITIVE
    );

    private static final Pattern P_QUEST = Pattern.compile("\\b(quest|tantangan|progres|badge|lencana|voucher|reward|hadiah)\\b");
    private static final Pattern P_SPLIT = Pattern.compile("\\b(split\\s*bill|patungan|bagi\\s*tagihan)\\b");
    private static final Pattern P_RECUR = Pattern.compile("\\b(ingatkan|jadwal|jadwalkan|jadwalin|rutin|tiap\\s+tanggal|setiap\\s+tanggal|tiap\\s+bulan|setiap\\s+bulan|tiap\\s+minggu)\\b");
    private static final Pattern P_ANOMALY = Pattern.compile("\\b(bengkak|boros|lonjakan|melonjak|anomali|kenapa.*naik|kenapa.*banyak|kebocoran)\\b");
    private static final Pattern P_MUTATION = Pattern.compile("\\b(habis berapa|berapa|pengeluaran|pemasukan|mutasi|transaksi|jajan|riwayat|cek)\\b");
    private static final Pattern P_TX_VERB = Pattern.compile("\\b(transfer(?:in|kan)?|kirim(?:in|kan)?|tf|trf|isi|topup|top-up|bayar)\\b");
    private static final Pattern P_TOPUP_VERB = Pattern.compile("\\b(isi|topup|top-up|top up|bayar)\\b");
    private static final Pattern P_EWALLET_NAME = Pattern.compile("\\b(gopay|ovo|linkaja|ewallet|e-wallet)\\b");
    private static final Pattern P_TRANSFER = Pattern.compile("\\b(transfer(?:in|kan)?|kirim(?:in|kan)?|tf|trf)\\b");

    /**
     * Intent keywords eligible for typo correction. Deliberately excludes amount words
     * ("juta", "ribu"), month names, and short tokens, so a name like "Juna" is never turned
     * into an amount and "tf"/"isi" are never guessed.
     */
    private static final Set<String> TYPO_LEXICON = Set.of(
            "transfer", "transferin", "transferkan", "kirim", "kirimin", "kirimkan",
            "topup", "gopay", "linkaja", "ewallet", "bayar",
            "mutasi", "pengeluaran", "pemasukan", "riwayat", "transaksi", "berapa",
            "quest", "tantangan", "progres", "lencana", "voucher", "reward", "hadiah",
            "bengkak", "boros", "lonjakan", "melonjak", "anomali", "kebocoran",
            "patungan", "jadwalkan", "ingatkan"
    );
    private static final Pattern WORD = Pattern.compile("\\p{L}+");
    private static final Pattern RECIPIENT_MARKER = Pattern.compile("(?:ke|buat|untuk|kepada)");

    public Tier0Result parse(String message) {
        if (message == null || message.isBlank()) {
            return new Tier0Result(ParsedAction.UNKNOWN, null, null, null, null, null);
        }
        String trimmed = message.trim();
        // Keyword typos are corrected for intent detection and keyword-driven slots only. Amount and
        // recipient extraction keep the user's original text so names are never "corrected".
        String normalized = normalizeTypos(trimmed);
        ParsedAction action = detectAction(normalized);
        Long amount = parseIndonesianAmount(trimmed);
        String recipient = action == ParsedAction.TRANSFER ? extractRecipientQuery(trimmed) : null;
        String provider = action == ParsedAction.TOPUP_EWALLET ? extractEwalletProvider(normalized) : null;
        String hint = action == ParsedAction.TOPUP_EWALLET ? extractEwalletHint(normalized) : null;
        ParsedMutationCriteria mut = action == ParsedAction.MUTATION_QUERY ? parseMutationCriteria(normalized) : null;
        return new Tier0Result(action, amount, recipient, provider, hint, mut);
    }

    /**
     * Replaces near-miss intent keywords ("trasnfer", "kirm", "gopya", "mutsi") with their canonical
     * form. A token is corrected only when it is >= 4 letters, not already a lexicon word, not in the
     * recipient slot (right after ke/buat/untuk/kepada), and exactly one lexicon word lies within
     * 1 edit (length 4-6) or 2 edits (length >= 7). Tokens of length <= 5 must also share the first
     * letter. Output is lowercase.
     */
    public String normalizeTypos(String message) {
        if (message == null || message.isBlank()) {
            return message;
        }
        String lower = message.toLowerCase();
        Matcher m = WORD.matcher(lower);
        StringBuilder out = new StringBuilder(lower.length());
        String prevWord = null;
        while (m.find()) {
            String token = m.group();
            String replacement = token;
            boolean recipientSlot = prevWord != null && RECIPIENT_MARKER.matcher(prevWord).matches();
            if (!recipientSlot && token.length() >= 4 && !TYPO_LEXICON.contains(token)) {
                int maxDist = token.length() >= 7 ? 2 : 1;
                Optional<String> fix = FuzzyMatchUtil.closestUnique(token, TYPO_LEXICON, maxDist);
                if (fix.isPresent() && (token.length() > 5 || fix.get().charAt(0) == token.charAt(0))) {
                    replacement = fix.get();
                }
            }
            m.appendReplacement(out, Matcher.quoteReplacement(replacement));
            prevWord = token;
        }
        m.appendTail(out);
        return out.toString();
    }

    public ParsedAction detectAction(String message) {
        String lower = message.toLowerCase();
        if (P_QUEST.matcher(lower).find()) return ParsedAction.QUEST_PROGRESS;
        if (P_SPLIT.matcher(lower).find()) return ParsedAction.SPLIT_BILL;
        if (P_RECUR.matcher(lower).find()) return ParsedAction.RECURRING;
        if (P_ANOMALY.matcher(lower).find()) return ParsedAction.SPENDING_ANOMALY;
        if (P_MUTATION.matcher(lower).find() && !P_TX_VERB.matcher(lower).find()) {
            return ParsedAction.MUTATION_QUERY;
        }
        if (P_TOPUP_VERB.matcher(lower).find() || P_EWALLET_NAME.matcher(lower).find()) {
            return ParsedAction.TOPUP_EWALLET;
        }
        if (P_TRANSFER.matcher(lower).find()) return ParsedAction.TRANSFER;
        return ParsedAction.UNKNOWN;
    }

    public Long parseIndonesianAmount(String text) {
        String normalized = text.toLowerCase().trim();
        if (normalized.matches(".*\\bsetengah\\s+juta\\b.*")) return 500_000L;
        if (normalized.matches(".*\\bsejuta\\b.*")) return 1_000_000L;
        if (normalized.matches(".*\\bseratus\\s+ribu\\b.*")) return 100_000L;
        if (normalized.matches(".*\\bgopek\\b.*")) return 500_000L;
        if (normalized.matches(".*\\bcepek\\b.*")) return 100_000L;
        if (normalized.matches(".*\\bgocap\\b.*")) return 50_000L;

        Matcher sm = SPOKEN_MATCH.matcher(normalized);
        if (sm.find()) {
            Long mult = SPOKEN_DIGITS.get(sm.group(1));
            String unit = sm.group(2).replaceAll("\\s+", " ");
            if (mult != null) {
                if ("juta".equals(unit)) return mult * 1_000_000L;
                if ("ratus ribu".equals(unit) || "ratus".equals(unit)) return mult * 100_000L;
                if ("puluh ribu".equals(unit)) return mult * 10_000L;
            }
        }

        Matcher um = UNIT_AMOUNT.matcher(normalized);
        if (um.find()) {
            try {
                double base = Double.parseDouble(um.group(1).replace(',', '.'));
                if (base <= 0) return null;
                String unit = um.group(2);
                if ("jt".equals(unit) || "juta".equals(unit)) {
                    return Math.round(base * 1_000_000.0);
                }
                return Math.round(base * 1_000.0);
            } catch (NumberFormatException ignored) {
                return null;
            }
        }

        Matcher pm = PLAIN_AMOUNT.matcher(normalized);
        if (pm.find()) {
            try {
                long parsed = Long.parseLong(pm.group(1).replace(".", ""));
                return parsed > 0 ? parsed : null;
            } catch (NumberFormatException ignored) {
                return null;
            }
        }
        return null;
    }

    public String extractRecipientQuery(String message) {
        String cleaned = UNIT_AMOUNT.matcher(message).replaceAll("");
        cleaned = SPOKEN_CLEANUP.matcher(cleaned).replaceAll("");
        cleaned = PLAIN_AMOUNT.matcher(cleaned).replaceAll("");
        cleaned = FILLER_WORDS.matcher(cleaned).replaceAll(" ").trim();

        Matcher m = RECIPIENT_KE.matcher(cleaned);
        if (m.find()) {
            String candidate = m.group(1).trim().replaceAll("\\s+", " ");
            return candidate.length() >= 2 ? candidate : null;
        }
        return null;
    }

    public String extractEwalletProvider(String message) {
        String lower = message.toLowerCase();
        if (lower.contains("gopay")) return "GOPAY";
        if (lower.contains("ovo")) return "OVO";
        if (lower.contains("linkaja")) return "LINKAJA";
        return null;
    }

    public String extractEwalletHint(String message) {
        String lower = message.toLowerCase();
        if (lower.contains("biasa") || lower.contains("rutin")) return "biasa";
        if (lower.contains("utama")) return "utama";
        return null;
    }

    private static final Map<Integer, String> MONTH_NAMES_ID = Map.ofEntries(
            Map.entry(1, "Januari"), Map.entry(2, "Februari"), Map.entry(3, "Maret"),
            Map.entry(4, "April"), Map.entry(5, "Mei"), Map.entry(6, "Juni"),
            Map.entry(7, "Juli"), Map.entry(8, "Agustus"), Map.entry(9, "September"),
            Map.entry(10, "Oktober"), Map.entry(11, "November"), Map.entry(12, "Desember")
    );

    private static final Map<String, Integer> MONTH_KEYWORDS = Map.ofEntries(
            Map.entry("januari", 1), Map.entry("jan", 1),
            Map.entry("februari", 2), Map.entry("feb", 2),
            Map.entry("maret", 3), Map.entry("mar", 3),
            Map.entry("april", 4), Map.entry("apr", 4),
            Map.entry("mei", 5),
            Map.entry("juni", 6), Map.entry("jun", 6),
            Map.entry("juli", 7), Map.entry("jul", 7),
            Map.entry("agustus", 8), Map.entry("agu", 8), Map.entry("agt", 8),
            Map.entry("september", 9), Map.entry("sep", 9),
            Map.entry("oktober", 10), Map.entry("okt", 10),
            Map.entry("november", 11), Map.entry("nov", 11),
            Map.entry("desember", 12), Map.entry("des", 12)
    );

    public ParsedMutationCriteria parseMutationCriteria(String message) {
        String lower = message.toLowerCase();
        YearMonth currentYm = YearMonth.now(WibTimeUtil.WIB_ZONE);
        String period = currentYm.toString();
        String periodLabel = WibTimeUtil.formatMonthLabel(period) + " (bulan ini)";

        if (lower.matches(".*\\b(bulan lalu)\\b.*")) {
            YearMonth prev = currentYm.minusMonths(1);
            period = prev.toString();
            periodLabel = WibTimeUtil.formatMonthLabel(period) + " (bulan lalu)";
        } else {
            for (Map.Entry<String, Integer> entry : MONTH_KEYWORDS.entrySet()) {
                if (lower.matches(".*\\b" + entry.getKey() + "\\b.*")) {
                    int m = entry.getValue();
                    int year = (m > currentYm.getMonthValue()) ? currentYm.getYear() - 1 : currentYm.getYear();
                    YearMonth targetYm = YearMonth.of(year, m);
                    period = targetYm.toString();
                    periodLabel = MONTH_NAMES_ID.get(m) + " " + year;
                    break;
                }
            }
        }

        boolean isIncome = lower.matches(".*\\b(pemasukan|gaji|uang masuk)\\b.*");

        if (lower.matches(".*\\b(tiket pesawat|pesawat|penerbangan)\\b.*")) {
            return new ParsedMutationCriteria(period, periodLabel, null, "Tiket Pesawat", "PESAWAT", false);
        }
        if (lower.matches(".*\\b(kopi|ngopi|makan|makanan|minuman|jajan|kuliner)\\b.*")) {
            String kw = lower.matches(".*\\b(kopi|ngopi)\\b.*") ? "KOPI" : null;
            return new ParsedMutationCriteria(period, periodLabel, "FOOD_BEVERAGE", "Makanan & minuman", kw, false);
        }
        if (lower.matches(".*\\b(transport|transportasi|ojek|kereta|commuter|bensin)\\b.*")) {
            return new ParsedMutationCriteria(period, periodLabel, "TRANSPORT", "Transportasi", null, false);
        }
        if (lower.matches(".*\\b(topup|top-up|top up|gopay|ovo|ewallet|e-wallet)\\b.*")) {
            return new ParsedMutationCriteria(period, periodLabel, "TOPUP", "Top-up", null, false);
        }
        if (lower.matches(".*\\b(belanja|shopping|marketplace)\\b.*")) {
            return new ParsedMutationCriteria(period, periodLabel, "SHOPPING", "Belanja", null, false);
        }
        if (lower.matches(".*\\b(kesehatan|apotek|obat|dokter)\\b.*")) {
            return new ParsedMutationCriteria(period, periodLabel, "HEALTH", "Kesehatan", null, false);
        }
        if (lower.matches(".*\\b(transfer|uang keluar)\\b.*")) {
            return new ParsedMutationCriteria(period, periodLabel, "OUTGOING_TRANSFER", "Uang keluar", null, false);
        }
        if (lower.matches(".*\\bgaji\\b.*")) {
            return new ParsedMutationCriteria(period, periodLabel, "SALARY", "Gaji", null, true);
        }
        return new ParsedMutationCriteria(period, periodLabel, null, isIncome ? "Pemasukan" : "Semua Pengeluaran", null, isIncome);
    }
}
