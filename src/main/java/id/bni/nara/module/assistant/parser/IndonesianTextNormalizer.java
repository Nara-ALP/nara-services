package id.bni.nara.module.assistant.parser;

import id.bni.nara.common.util.FuzzyMatchUtil;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Pure Indonesian chat text normalizer: expands safe shorthand abbreviations, collapses letter
 * elongations (only when matching real/lexicon words so gibberish stays intact), and repairs
 * near-miss intent keyword typos outside recipient name positions (extracted from Tier0IndonesianParser per SRP).
 */
@Component
public class IndonesianTextNormalizer {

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
    private static final Pattern ELONGATED_LETTERS = Pattern.compile("([\\p{L}])\\1{2,}");
    private static final Pattern ANY_REPEATED_LETTERS = Pattern.compile("([\\p{L}])\\1+");
    private static final Pattern RECIPIENT_MARKER = Pattern.compile("(?:ke|buat|untuk|kepada)");

    /** Safe, unambiguous Indonesian chat shorthand expanded outside recipient slots. */
    private static final Map<String, String> CHAT_ABBREVIATIONS = Map.ofEntries(
            Map.entry("brp", "berapa"),
            Map.entry("bln", "bulan"),
            Map.entry("mgg", "minggu"),
            Map.entry("gmn", "gimana"),
            Map.entry("bgt", "banget"),
            Map.entry("blm", "belum"),
            Map.entry("udh", "udah"),
            Map.entry("sdh", "sudah"),
            Map.entry("skrg", "sekarang"),
            Map.entry("kmrn", "kemarin"),
            Map.entry("tgl", "tanggal"),
            Map.entry("utk", "untuk"),
            Map.entry("bwt", "buat"),
            Map.entry("yg", "yang"),
            Map.entry("dr", "dari"),
            Map.entry("td", "tadi"),
            Map.entry("klo", "kalau"),
            Map.entry("byr", "bayar"),
            Map.entry("brpa", "berapa"),
            Map.entry("brapa", "berapa")
    );

    private static final int MIN_TYPO_TOKEN_LENGTH = 4;
    private static final int LONG_TOKEN_LENGTH_THRESHOLD = 9;
    private static final int DEFAULT_MAX_EDIT_DISTANCE = 1;
    private static final int LONG_TOKEN_MAX_EDIT_DISTANCE = 2;

    private static final Set<String> KNOWN_WORDS = loadKnownWords();

    /**
     * Whole words of the IndoBERT vocabulary (nlp-training/export_known_words.py). A token found here is a
     * real word and is never "corrected": "tabungan" must not become "patungan", "beberapa" must not
     * become "berapa". Missing resource only disables this guard, it never breaks parsing.
     */
    private static Set<String> loadKnownWords() {
        try (var in = IndonesianTextNormalizer.class.getResourceAsStream("/nlu/known-words.txt")) {
            if (in == null) {
                return Set.of();
            }
            Set<String> words = new HashSet<>();
            for (String line : new String(in.readAllBytes(), StandardCharsets.UTF_8).split("\\R")) {
                if (!line.isBlank()) {
                    words.add(line.trim());
                }
            }
            return Set.copyOf(words);
        } catch (IOException ex) {
            return Set.of();
        }
    }

    /**
     * Replaces near-miss intent keywords ("trasnfer", "kirm", "gopya", "mutsi") with their canonical
     * form. Output is lowercase.
     */
    public String normalizeTypos(String message) {
        if (message == null || message.isBlank()) {
            return message;
        }
        String lowercaseMessage = message.toLowerCase(Locale.ROOT);
        Matcher wordMatcher = WORD.matcher(lowercaseMessage);
        StringBuilder normalizedMessageBuilder = new StringBuilder(lowercaseMessage.length());
        String previousWord = null;

        while (wordMatcher.find()) {
            String currentWord = wordMatcher.group();
            String correctedWord = resolveTypoCorrection(currentWord, previousWord);
            wordMatcher.appendReplacement(normalizedMessageBuilder, Matcher.quoteReplacement(correctedWord));
            previousWord = currentWord;
        }
        wordMatcher.appendTail(normalizedMessageBuilder);
        return normalizedMessageBuilder.toString();
    }

    /** Collapses 3+ repeated letters only when the collapsed form is a real/lexicon word (leaves gibberish untouched). */
    public static String collapseElongation(String word) {
        if (word == null || word.length() < 3 || !ELONGATED_LETTERS.matcher(word).find()) {
            return word;
        }
        String single = ELONGATED_LETTERS.matcher(word).replaceAll("$1");
        if (single.length() >= 2 && (TYPO_LEXICON.contains(single) || KNOWN_WORDS.contains(single) || CHAT_ABBREVIATIONS.containsKey(single))) {
            return single;
        }
        String doubled = ELONGATED_LETTERS.matcher(word).replaceAll("$1$1");
        if (doubled.length() >= 2 && (TYPO_LEXICON.contains(doubled) || KNOWN_WORDS.contains(doubled))) {
            return doubled;
        }
        String squeezed = ANY_REPEATED_LETTERS.matcher(word).replaceAll("$1");
        if (squeezed.length() >= 2 && TYPO_LEXICON.contains(squeezed)) {
            return squeezed;
        }
        return word;
    }

    private String resolveTypoCorrection(String currentWord, String previousWord) {
        boolean isRecipientPosition = previousWord != null && RECIPIENT_MARKER.matcher(previousWord).matches();
        if (isRecipientPosition) {
            return currentWord;
        }
        String collapsed = collapseElongation(currentWord);
        String expanded = CHAT_ABBREVIATIONS.getOrDefault(collapsed, collapsed);
        if (!expanded.equals(currentWord)
                && (TYPO_LEXICON.contains(expanded) || KNOWN_WORDS.contains(expanded) || CHAT_ABBREVIATIONS.containsKey(collapsed))) {
            return expanded;
        }
        if (!isEligibleForTypoCorrection(expanded, previousWord)) {
            return expanded;
        }
        int maxEditDistance = expanded.length() >= LONG_TOKEN_LENGTH_THRESHOLD
                ? LONG_TOKEN_MAX_EDIT_DISTANCE
                : DEFAULT_MAX_EDIT_DISTANCE;
        return FuzzyMatchUtil.closestUnique(expanded, TYPO_LEXICON, maxEditDistance)
                .filter(candidateKeyword -> candidateKeyword.charAt(0) == expanded.charAt(0))
                .orElse(expanded);
    }

    private boolean isEligibleForTypoCorrection(String currentWord, String previousWord) {
        boolean isRecipientPosition = previousWord != null && RECIPIENT_MARKER.matcher(previousWord).matches();
        return !isRecipientPosition
                && currentWord.length() >= MIN_TYPO_TOKEN_LENGTH
                && !TYPO_LEXICON.contains(currentWord)
                && !KNOWN_WORDS.contains(currentWord);
    }
}
