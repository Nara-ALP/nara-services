package id.bni.nara.module.assistant.parser;

import id.bni.nara.common.util.IndonesianNumberParser;
import id.bni.nara.common.util.WibTimeUtil;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Deterministic Tier-0 Indonesian intent classifier and transfer/top-up/amount slot extractor.
 * Text normalization is delegated to {@link IndonesianTextNormalizer} and mutation criteria parsing
 * is delegated to {@link MutationCriteriaParser} (SRP).
 */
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
        NAVIGATE,
        UNKNOWN
    }

    public record ParsedMutationCriteria(
            String period,
            String periodLabel,
            String categoryCode,
            String categoryLabel,
            String keywordFilter,
            boolean isIncomeQuery,
            OffsetDateTime startInclusive,
            OffsetDateTime endExclusive,
            Long exactAmount
    ) {
        public ParsedMutationCriteria(String period, String periodLabel, String categoryCode, String categoryLabel,
                                      String keywordFilter, boolean isIncomeQuery,
                                      OffsetDateTime startInclusive, OffsetDateTime endExclusive) {
            this(period, periodLabel, categoryCode, categoryLabel, keywordFilter, isIncomeQuery,
                    startInclusive, endExclusive, null);
        }

        public ParsedMutationCriteria(String period, String periodLabel, String categoryCode,
                                      String categoryLabel, String keywordFilter, boolean isIncomeQuery) {
            this(period, periodLabel, categoryCode, categoryLabel, keywordFilter, isIncomeQuery, null, null);
        }

        public boolean hasDateRange() {
            return startInclusive != null;
        }

        ParsedMutationCriteria withRange(String newPeriod, String label, OffsetDateTime start, OffsetDateTime end) {
            return new ParsedMutationCriteria(newPeriod, label, categoryCode, categoryLabel, keywordFilter,
                    isIncomeQuery, start, end, exactAmount);
        }
    }

    public record Tier0Result(
            ParsedAction action,
            Long amount,
            String recipientAlias,
            String ewalletProvider,
            String ewalletHint,
            ParsedMutationCriteria mutationCriteria
    ) {
    }

    private record AmountHit(int start, long value) {
    }

    private record AmountReading(Long amount, boolean conflicting) {
    }

    private static final AmountReading NO_AMOUNT = new AmountReading(null, false);

    private static final Pattern UNIT_AMOUNT = Pattern.compile(
            "(?:rp\\s*)?(\\d+(?:[.,]\\d+)?)\\s*(rb|rbu|ribu|rebu|k|jt|jeti|juta)\\b",
            Pattern.CASE_INSENSITIVE
    );
    private static final Pattern PLAIN_AMOUNT = Pattern.compile(
            "(?:rp\\.?\\s*)?(\\d{1,3}(?:\\.\\d{3})+|\\d{4,11})(?:,-|,00)?\\b",
            Pattern.CASE_INSENSITIVE
    );
    private static final Pattern FILLER_WORDS = Pattern.compile(
            "\\b(mau|tolong|coba|dong|ya|yah|aja|deh|sih|nih|dulu|sekarang|sebesar|senilai|nominal|rupiah"
                    + "|skrg|skr|skrng|tadi|td|barusan|kemarin|kemaren|kmrn|(?:hari|pagi|siang|sore|malam)\\s+ini"
                    + "|segera|please|pls|plis)\\b",
            Pattern.CASE_INSENSITIVE
    );
    private static final String AMOUNT_MARK = " | ";
    private static final Pattern RECIPIENT_KE = Pattern.compile(
            "(?:(?:transfer|kirim|tf|trf)\\w*\\s+(?:buat|untuk)|\\bke)\\s+([a-zA-Z\\s]{2,30})",
            Pattern.CASE_INSENSITIVE
    );
    private static final Set<String> NOT_A_NAME_AFTER_VERB = Set.of(
            "duit", "uang", "dana", "saldo", "lagi", "pakai", "pake", "via", "lewat", "dari", "sama", "juga", "dong",
            "ke", "buat", "untuk", "terakhir", "ulang", "seperti", "kayak", "kaya"
    );
    private static final Pattern TRAILING_PURPOSE = Pattern.compile(
            "\\s+(?:buat|untuk|utk|bwt|soalnya|karena|krn|biar|sama\\s+(?:kayak|kaya|seperti)|kayak|kaya|seperti|terakhir|lagi)\\b.*$",
            Pattern.CASE_INSENSITIVE
    );
    private static final Pattern REPEAT_INTENT = Pattern.compile(
            "\\b(?:ulangi|ulangin|repeat|sama\\s+(?:kayak|seperti|kaya)\\s+(?:terakhir|kemarin|kemaren|sebelumnya|minggu\\s+lalu|bulan\\s+lalu)"
                    + "|(?:kayak|kaya|seperti)\\s+(?:terakhir|kemarin|kemaren|biasa|sebelumnya|minggu\\s+lalu|bulan\\s+lalu)"
                    + "|(?:transfer|kiriman|top\\s*-?up|isi\\s+ulang)\\s+terakhir)\\b",
            Pattern.CASE_INSENSITIVE
    );
    private static final Pattern RECIPIENT_AFTER_VERB = Pattern.compile(
            "\\b(?:transfer(?:in|kan)?|kirim(?:in|kan)?|ngirim(?:in)?|tf(?:in|kan)?|trf(?:in)?)\\s+"
                    + "(?:(?:duit|uang|dana)\\s+)?([a-zA-Z][a-zA-Z\\s]{1,29})",
            Pattern.CASE_INSENSITIVE
    );

    private static final Pattern P_QUEST = Pattern.compile(
            "\\b(quest|tantangan|progres|badge|lencana|voucher|reward|hadiah"
                    + "|misi(?:ku|\\s+(?:aku|saya|hemat|harian|mingguan|hari\\s+ini)))\\b");
    private static final Pattern P_SPLIT = Pattern.compile("\\b(split\\s*bill|patungan|bagi\\s*tagihan)\\b");
    private static final Pattern P_ONE_PAYEE = Pattern.compile("\\bke\\s+\\p{L}{2,}");
    private static final Pattern P_SPLIT_GROUP = Pattern.compile(
            "\\b(?:dan|sama|bareng|bagi|dibagi|orang|org|masing|rata|semua|teman-?teman|temen-?temen"
                    + "|ber(?:dua|tiga|empat|lima|enam|tujuh|delapan|sembilan|sepuluh))\\b|\\bke\\s+\\p{L}+\\s*[,&]\\s*\\p{L}");
    private static final Pattern P_RECUR = Pattern.compile(
            "\\b(ingatkan|jadwal|jadwalkan|jadwalin|rutin|tiap\\s+tanggal|setiap\\s+tanggal|tiap\\s+bulan|setiap\\s+bulan|tiap\\s+minggu)\\b");
    private static final Pattern P_ANOMALY = Pattern.compile(
            "\\b(bengkak|boros|lonjakan|melonjak|anomali|kenapa.*naik|kenapa.*banyak|kebocoran)\\b");
    private static final Pattern P_MUTATION_STRONG = Pattern.compile(
            "\\b(habis berapa|pengeluaran\\w*|pemasukan\\w*|mutasi|transaksi|jajan|riwayat|uang masuk|uang keluar)\\b");
    private static final Pattern P_MUTATION_WEAK = Pattern.compile("\\b(berapa|cek)\\b");
    private static final Pattern P_MONEY_CONTEXT = Pattern.compile(
            "\\b(uang|duit|duitku|gaji|belanja|belanjaan|beli|kopi|ngopi|makan|makanan|minuman|transport|bensin|ojek"
                    + "|kategori|rekening|tabungan|dompet|hiburan|langganan|tagihan|listrik|pulsa|kuota|keuangan|kas"
                    + "|ewallet|e-wallet|gopay|ovo|linkaja)\\b");
    private static final String TRANSFER_VERBS =
            "transfer(?:in|kan)?|kirim(?:in|kan)?|ngirim(?:in)?|tf(?:in|kan)?|trf(?:in)?"
                    + "|pindah(?:in|kan)\\s+(?:duit|uang|dana|saldo)";
    private static final Pattern P_TX_VERB = Pattern.compile("\\b(" + TRANSFER_VERBS + "|isi|topup|top-up|bayar)\\b");
    private static final Pattern P_TOPUP_VERB = Pattern.compile("\\b(isi|topup|top-up|top up)\\b");
    private static final Pattern P_EWALLET_NAME = Pattern.compile("\\b(go\\s?pay|ovo|link\\s?aja|ewallet|e-wallet)\\b");
    private static final Pattern P_TRANSFER = Pattern.compile("\\b(" + TRANSFER_VERBS + ")\\b");

    private static final String ME = "(?:aku|saya|gue|gua|gw)";
    private static final String SEND = "(?:transfer(?:in|kan)?|kirim(?:in|kan)?|ngirim(?:in)?|tf(?:in|kan)?|trf(?:in)?)";
    private static final Pattern P_HISTORY_NOUN = Pattern.compile("\\b(?:riwayat|mutasi|histor[iy]|rekap)\\b");
    private static final Pattern P_HISTORY_QUESTION = Pattern.compile(
            "\\b(?:kapan\\b.*\\b(?:terakhir|pernah)|terakhir\\s+kali|kali\\s+terakhir|last\\s+transfer"
                    + "|(?:berapa|brapa)\\s+(?:kali|total)|total\\b.*\\bberapa|how\\s+many\\s+times"
                    + "|(?<!belum )pernah\\s+(?:gak|ga|nggak|ngga|" + ME + "|" + SEND + ")"
                    + "|(?:transfer(?:an)?|uang|duit|dana)\\s+(?:yang\\s+)?(?:masuk|keluar)|transfer(?:an)?\\s+dari\\b.*\\bmasuk|incoming"
                    + "|siapa\\s+(?:(?:aja|saja)\\s+)?yang\\s+(?:\\w+\\s+)?" + SEND
                    + "|" + SEND + "\\s+ke\\s+siapa\\s+(?:aja|saja))\\b");
    private static final Pattern P_NOT_HISTORY = Pattern.compile(
            "\\b(?:biaya\\w*|admin|fee|limit\\w*|maksimal|cara\\w*|(?:seperti|kayak|kaya)\\s+(?:yang\\s+)?terakhir)\\b");
    private static final Pattern P_LEDGER_TRACE = Pattern.compile(
            "\\b(?:(?:ke|ter|di)?potong(?:an)?|(?:ke|ter|di|auto)?deb[ie]t|transaksi|mutasi|tagihan|transferan|masuk|keluar|ditarik)\\b");
    private static final Pattern P_WHICH_ONE = Pattern.compile(
            "\\b(?:apaan|apa\\s+(?:ya|yah|sih|itu|tuh|nih|ini)|(?:itu|ini|tuh)\\s+apa|(?:buat|untuk|dari|transaksi)\\s+(?:apa|siapa|mana)"
                    + "|(?:ga|gak|gk|nggak|ngga|tidak|tak)\\s+(?:(?:aku|saya)\\s+)?(?:ngerasa|merasa|kenal\\w*|tau|tahu))\\b");
    private static final Pattern P_AMOUNT_RANGE = Pattern.compile(
            "\\b(?:di\\s?atas|di\\s?bawah|lebih|kurang|minimal|maksimal|antara|sampai|apa\\s+(?:aja|saja))\\b");
    private static final Pattern P_ONE_PAYEE_COMMAND = Pattern.compile("^\\W*(?:tolong\\s+|mau\\s+)?" + SEND + "\\b");
    private static final Pattern YEAR_NUMBER = Pattern.compile("\\b20\\d{2}\\b");

    private static final Pattern OLD_VALUE_MARKER = Pattern.compile(
            "(?:\\bdari|\\bbukan|\\b(?:gak|ga|gk|nggak|ngga|enggak|engga|tidak|tak)\\s+jadi|\\bbatal(?:in|kan)?|\\bsemula|\\btadinya|\\bawalnya|\\bsisa|\\btinggal|\\bsaldo(?:ku|nya)?)"
                    + "\\s*(?:rp\\.?\\s*)?$");
    private static final Pattern NEW_VALUE_MARKER = Pattern.compile(
            "\\b(?:jadi|jadinya|jdi|ganti|diganti|ubah|diubah|tapi|tp)\\s*(?:ke\\s+)?(?:rp\\.?\\s*)?$");
    private static final Pattern NEGATED_JADI = Pattern.compile(
            "\\b(?:gak|ga|gk|nggak|ngga|enggak|engga|tidak|tak)\\s+(?:jadi|jdi)\\s*(?:rp\\.?\\s*)?$");

    private final IndonesianTextNormalizer textNormalizer;
    private final MutationCriteriaParser mutationCriteriaParser;

    @Autowired
    public Tier0IndonesianParser(
            IndonesianTextNormalizer textNormalizer,
            MutationCriteriaParser mutationCriteriaParser
    ) {
        this.textNormalizer = textNormalizer;
        this.mutationCriteriaParser = mutationCriteriaParser;
    }

    public Tier0IndonesianParser() {
        this(new IndonesianTextNormalizer(), new MutationCriteriaParser());
    }

    public Tier0Result parse(String message) {
        if (message == null || message.isBlank()) {
            return new Tier0Result(ParsedAction.UNKNOWN, null, null, null, null, null);
        }
        String trimmed = message.trim();
        String normalized = normalizeTypos(trimmed);
        return slotsFor(detectAction(normalized), trimmed);
    }

    public Tier0Result slotsFor(ParsedAction action, String message) {
        String trimmed = message.trim();
        String normalized = normalizeTypos(trimmed);
        Long amount = parseIndonesianAmount(trimmed);
        String recipient = action == ParsedAction.TRANSFER ? extractRecipientQuery(trimmed) : null;
        String provider = action == ParsedAction.TOPUP_EWALLET ? extractEwalletProvider(normalized) : null;
        String hint = action == ParsedAction.TOPUP_EWALLET ? extractEwalletHint(normalized) : null;
        ParsedMutationCriteria mut = action == ParsedAction.MUTATION_QUERY ? parseMutationCriteria(normalized) : null;
        return new Tier0Result(action, amount, recipient, provider, hint, mut);
    }

    public String normalizeTypos(String message) {
        return textNormalizer.normalizeTypos(message);
    }

    static String collapseElongation(String word) {
        return IndonesianTextNormalizer.collapseElongation(word);
    }

    public ParsedAction detectAction(String message) {
        String lower = message.toLowerCase();
        if (P_QUEST.matcher(lower).find()) return ParsedAction.QUEST_PROGRESS;
        if (asksAboutOneTransaction(lower)) return ParsedAction.MUTATION_QUERY;
        boolean sharedCost = P_SPLIT.matcher(lower).find();
        if (sharedCost && !paysOnePerson(lower)) return ParsedAction.SPLIT_BILL;
        if (P_RECUR.matcher(lower).find()) return ParsedAction.RECURRING;
        if (P_ANOMALY.matcher(lower).find()) return ParsedAction.SPENDING_ANOMALY;
        if (isHistoryQuestion(lower)) return ParsedAction.MUTATION_QUERY;
        if (sharedCost) return ParsedAction.TRANSFER;
        boolean mutationSignal = P_MUTATION_STRONG.matcher(lower).find()
                || (P_MUTATION_WEAK.matcher(lower).find() && P_MONEY_CONTEXT.matcher(lower).find());
        if (mutationSignal && !P_TX_VERB.matcher(lower).find()) {
            return ParsedAction.MUTATION_QUERY;
        }
        if (P_TOPUP_VERB.matcher(lower).find() || P_EWALLET_NAME.matcher(lower).find()) {
            return ParsedAction.TOPUP_EWALLET;
        }
        if (P_TRANSFER.matcher(lower).find()) return ParsedAction.TRANSFER;
        return ParsedAction.UNKNOWN;
    }

    public static boolean isLastTimeQuestion(String message) {
        return MutationCriteriaParser.isLastTimeQuestion(message);
    }

    public static boolean isRepeatIntent(String message) {
        return message != null && !message.isBlank() && REPEAT_INTENT.matcher(message).find();
    }

    public Long parseIndonesianAmount(String text) {
        AmountReading r = readAmounts(text);
        return r.conflicting() ? null : r.amount();
    }

    public boolean hasConflictingAmounts(String text) {
        return readAmounts(text).conflicting();
    }

    public String extractRecipientQuery(String message) {
        String cleaned = UNIT_AMOUNT.matcher(message).replaceAll(AMOUNT_MARK);
        cleaned = IndonesianNumberParser.replaceAmountPhrases(cleaned, AMOUNT_MARK);
        cleaned = PLAIN_AMOUNT.matcher(cleaned).replaceAll(AMOUNT_MARK);
        cleaned = FILLER_WORDS.matcher(cleaned).replaceAll(" ").trim();
        String recipient = findRecipient(cleaned);
        return recipient != null ? recipient : findRecipient(cleaned.replace(AMOUNT_MARK.trim(), " "));
    }

    public String extractEwalletProvider(String message) {
        String lower = message.toLowerCase();
        if (lower.matches("(?s).*\\bgo\\s?pay\\b.*")) return "GOPAY";
        if (lower.contains("ovo")) return "OVO";
        if (lower.matches("(?s).*\\blink\\s?aja\\b.*")) return "LINKAJA";
        return null;
    }

    public String extractEwalletHint(String message) {
        String lower = message.toLowerCase();
        if (lower.contains("biasa") || lower.contains("rutin")) return "biasa";
        if (lower.contains("utama")) return "utama";
        return null;
    }

    public ParsedMutationCriteria parseMutationCriteria(String message) {
        return parseMutationCriteria(message, WibTimeUtil.nowWib());
    }

    public ParsedMutationCriteria parseMutationCriteria(String message, OffsetDateTime nowWib) {
        String lower = message.toLowerCase();
        Long exactAmount = asksAboutOneTransaction(lower) ? parseIndonesianAmount(lower) : null;
        return mutationCriteriaParser.parse(message, nowWib, exactAmount);
    }

    private boolean paysOnePerson(String lower) {
        return P_ONE_PAYEE.matcher(lower).find() && !P_SPLIT_GROUP.matcher(lower).find()
                && (P_TRANSFER.matcher(lower).find() || !readAmounts(lower).equals(NO_AMOUNT));
    }

    private boolean isHistoryQuestion(String lower) {
        boolean namesTransaction = P_TX_VERB.matcher(lower).find() || P_TOPUP_VERB.matcher(lower).find();
        if (!namesTransaction || P_NOT_HISTORY.matcher(lower).find()) {
            return false;
        }
        return P_HISTORY_NOUN.matcher(lower).find() || (P_HISTORY_QUESTION.matcher(lower).find()
                && readAmounts(YEAR_NUMBER.matcher(lower).replaceAll(" ")).equals(NO_AMOUNT));
    }

    private boolean asksAboutOneTransaction(String lower) {
        return P_LEDGER_TRACE.matcher(lower).find() && P_WHICH_ONE.matcher(lower).find()
                && !P_AMOUNT_RANGE.matcher(lower).find() && !P_ONE_PAYEE_COMMAND.matcher(lower).find()
                && parseIndonesianAmount(lower) != null;
    }

    private AmountReading readAmounts(String text) {
        if (text == null || text.isBlank()) {
            return NO_AMOUNT;
        }
        String normalized = text.toLowerCase();
        List<AmountHit> hits = new ArrayList<>();
        boolean[] taken = new boolean[normalized.length()];

        Matcher um = UNIT_AMOUNT.matcher(normalized);
        int lastMillionEnd = -1;
        while (um.find()) {
            try {
                double base = Double.parseDouble(um.group(1).replace(',', '.'));
                String unit = um.group(2);
                boolean million = "jt".equals(unit) || "juta".equals(unit) || "jeti".equals(unit);
                long value = million ? Math.round(base * 1_000_000.0) : Math.round(base * 1_000.0);
                boolean compoundTail = !million && value < 1_000_000 && lastMillionEnd >= 0
                        && normalized.substring(lastMillionEnd, um.start()).isBlank();
                if (compoundTail) {
                    AmountHit head = hits.removeLast();
                    hits.add(new AmountHit(head.start(), head.value() + value));
                } else if (value > 0) {
                    hits.add(new AmountHit(um.start(), value));
                }
                lastMillionEnd = million && value > 0 ? um.end() : -1;
                Arrays.fill(taken, um.start(), um.end(), true);
            } catch (NumberFormatException ignored) {
                // not an amount
            }
        }
        for (IndonesianNumberParser.Span sp : IndonesianNumberParser.findAmountSpans(normalized)) {
            if (sp.value() > 0 && !taken[sp.start()]) {
                hits.add(new AmountHit(sp.start(), sp.value()));
            }
        }
        if (hits.isEmpty()) {
            List<AmountHit> plain = new ArrayList<>();
            List<AmountHit> longRuns = new ArrayList<>();
            Matcher pm = PLAIN_AMOUNT.matcher(normalized);
            while (pm.find()) {
                String raw = pm.group(1);
                try {
                    long parsed = Long.parseLong(raw.replace(".", ""));
                    if (parsed <= 0) {
                        continue;
                    }
                    AmountHit hit = new AmountHit(pm.start(), parsed);
                    if (!raw.contains(".") && raw.length() >= 10) {
                        longRuns.add(hit);
                    } else {
                        plain.add(hit);
                    }
                } catch (NumberFormatException ignored) {
                    // not an amount
                }
            }
            hits = plain.isEmpty() ? longRuns : plain;
        }
        if (hits.isEmpty()) {
            return NO_AMOUNT;
        }
        hits.sort(Comparator.comparingInt(AmountHit::start));
        if (hits.stream().map(AmountHit::value).distinct().count() == 1) {
            return new AmountReading(hits.getFirst().value(), false);
        }

        Long newest = null;
        List<AmountHit> kept = new ArrayList<>();
        for (AmountHit h : hits) {
            String before = normalized.substring(Math.max(0, h.start() - 25), h.start());
            if (NEW_VALUE_MARKER.matcher(before).find() && !NEGATED_JADI.matcher(before).find()) {
                newest = h.value();
            }
            if (!OLD_VALUE_MARKER.matcher(before).find()) {
                kept.add(h);
            }
        }
        if (newest != null) {
            return new AmountReading(newest, false);
        }
        if (!kept.isEmpty() && kept.size() < hits.size()
                && kept.stream().map(AmountHit::value).distinct().count() == 1) {
            return new AmountReading(kept.getFirst().value(), false);
        }
        return new AmountReading(null, true);
    }

    private static String findRecipient(String cleaned) {
        Matcher m = RECIPIENT_KE.matcher(cleaned);
        if (m.find()) {
            String candidate = TRAILING_PURPOSE.matcher(m.group(1).trim()).replaceFirst("").replaceAll("\\s+", " ");
            return candidate.length() >= 2 ? candidate : null;
        }
        m = RECIPIENT_AFTER_VERB.matcher(cleaned);
        if (m.find()) {
            String candidate = TRAILING_PURPOSE.matcher(m.group(1).trim()).replaceFirst("").replaceAll("\\s+", " ");
            String firstWord = candidate.split(" ")[0].toLowerCase(Locale.ROOT);
            return candidate.length() >= 2 && !NOT_A_NAME_AFTER_VERB.contains(firstWord) ? candidate : null;
        }
        return null;
    }
}
