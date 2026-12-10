package id.bni.nara.module.assistant.service;

import id.bni.nara.common.util.FuzzyMatchUtil;
import id.bni.nara.common.util.IdrFormatter;
import id.bni.nara.module.accounts.model.entity.Account;
import id.bni.nara.module.accounts.repository.AccountRepository;
import id.bni.nara.module.assistant.parser.Tier0IndonesianParser;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Multi-turn context for assistant transfers: finds the active transfer draft created earlier in the
 * same chat session and extracts follow-up slots ("jadinya 500k aja", "eh ke budi aja",
 * "pakai rekening bisnis") that revise it.
 */
@Service
public class TransferFollowUpService {

    public record ActiveDraft(
            String draftId,
            String intentId,
            String recipientId,
            String sourceAccountId,
            Long amount,
            String holderName
    ) {
    }

    /** Intent-log outcome marking "did you mean ...?" for a typo'd recipient; no draft exists yet. */
    public static final String SUGGESTION_OUTCOME = "RECIPIENT_SUGGESTION";

    public record SuggestedRecipient(String id, String aliasName, String accountHolderName) {
        public String displayName() {
            return aliasName != null && !aliasName.isBlank() ? aliasName : accountHolderName;
        }
    }

    /** A recipient suggestion awaiting the user's yes/no, recovered from the session's last intent log. */
    public record PendingSuggestion(String intentId, String queryName, Long amount, List<SuggestedRecipient> candidates) {
    }

    public enum ConfirmationReply { YES, NO, NONE }

    /** Slots found in a follow-up message. A null field means the user did not mention it. */
    public record FollowUpSlots(Long amount, String recipientQuery, Account sourceAccount, String amountNote) {
        public FollowUpSlots(Long amount, String recipientQuery, Account sourceAccount) {
            this(amount, recipientQuery, sourceAccount, null);
        }

        public FollowUpSlots withRelativeAmount(RelativeAmount rel) {
            return new FollowUpSlots(rel.amount(), recipientQuery, sourceAccount, rel.note());
        }

        public boolean isEmpty() {
            return amount == null && recipientQuery == null && sourceAccount == null;
        }
    }

    /**
     * An amount revision relative to the draft ("tambah 50rb lagi", "kurangi 20rb", "dua kali lipat",
     * "setengahnya"). {@code amount} is null when the result would be zero or negative.
     */
    public record RelativeAmount(Long amount, String note) {
        public boolean valid() {
            return amount != null && amount > 0;
        }
    }

    private static final Pattern REL_ADD = Pattern.compile(
            "\\b(?:tambah(?:in|kan|i)?|ditambah(?:in)?|plus|naik(?:in|kan)?|dinaikin)\\b(?!\\s+(?:jadi|jadinya|ke)\\b)(?:\\s+lagi)?\\s+(?:rp\\.?\\s*)?(?=\\S)");
    private static final Pattern REL_SUB = Pattern.compile(
            "\\b(?:kurang(?:in|i|kan)?|dikurang(?:in|i)?|potong|minus|turun(?:in|kan)?|diturunin)\\b(?!\\s+(?:jadi|jadinya|ke|lebih)\\b)(?:\\s+lagi)?\\s+(?:rp\\.?\\s*)?(?=\\S)");
    private static final Pattern REL_DOUBLE = Pattern.compile("\\b(?:dua\\s+kali(?:\\s+lipat)?(?:nya)?|2\\s*x|2\\s+kali|dobel(?:in)?|double)\\b");
    private static final Pattern REL_HALF = Pattern.compile(
            "\\b(?:setengahnya|separuhnya|separuh|setengah\\s+(?:aja|saja|dari|nya|deh)|(?:jadi|jadiin)\\s+setengah)\\b(?!\\s*(?:juta|jt|ribu|rb|k)\\b)");

    private static final Pattern SOURCE_PHRASE = Pattern.compile(
            "\\b(?:(?:pakai|pake|pakek|dari|via|lewat)\\s+(?:rekening|rek|akun)?"
                    + "|(?:ganti|pindah)\\s+(?:ke\\s+)?(?:rekening|rek|akun))"
                    + "\\s*(\\d{4,}|\\p{L}[\\p{L} ]{0,30})",
            Pattern.CASE_INSENSITIVE
    );
    private static final Set<String> SOURCE_STOPWORDS = Set.of(
            "rekening", "rek", "akun", "tabungan", "yang", "aja", "deh", "dong", "ya", "sih", "nih", "saja", "ku", "aku", "saya"
    );
    private static final Pattern DIGITS = Pattern.compile("\\d{4,}");
    private static final Pattern REPLY_YES = Pattern.compile(
            "^(?:iya+|iy|ya+|y|yes|yup|yap|yoi|betul|benar|bener|ok|oke|okay|okey|sip|lanjut|boleh|setuju|mantap|gas)\\b");
    private static final Pattern REPLY_NO = Pattern.compile(
            "^(?:bukan|tidak|enggak|engga|nggak|ngga|gak|ga|salah|batal|cancel|no|jangan)\\b");
    private static final Set<String> NAME_STOPWORDS = Set.of(
            "iya", "ya", "yang", "itu", "aja", "deh", "dong", "si", "ke", "kak", "pak", "bu", "mas", "mbak", "maksud", "maksudnya", "aku");
    private static final Pattern AMOUNT_TOKEN = Pattern.compile("(?:rp)?\\d+(?:[.,]\\d+)*(?:rb|ribu|k|jt|juta)?");
    /** Words that may surround a bare amount in a revision ("eh jadinya 500k aja deh") without adding meaning. */
    private static final Set<String> REVISION_WORDS = Set.of(
            "jadi", "jadinya", "aja", "saja", "deh", "dong", "ya", "yah", "eh", "sih", "nih", "yaudah", "udah", "ok", "oke",
            "ganti", "ubah", "diganti", "diubah", "nominal", "nominalnya", "transfer", "transfernya", "kirim", "kirimnya",
            "rp", "rupiah", "mau", "tolong", "kok", "gak", "nggak", "ga", "tapi", "bukan", "kalo", "kalau", "dulu",
            "cukup", "segitu", "aku", "saya", "ku", "sebesar", "senilai",
            "naikin", "dinaikin", "turunin", "diturunin", "tambahin", "kurangin",
            "setengah", "sejuta", "seratus", "gopek", "cepek", "gocap", "seceng", "noceng", "goceng", "ceban", "goban", "satu", "dua", "tiga", "empat", "lima", "enam",
            "tujuh", "delapan", "sembilan", "sepuluh", "puluh", "ratus", "ribu", "juta", "rb", "jt", "k"
    );

    private final JdbcTemplate jdbcTemplate;
    private final Tier0IndonesianParser tier0Parser;
    private final AccountRepository accountRepository;
    private final ObjectMapper objectMapper;

    public TransferFollowUpService(
            JdbcTemplate jdbcTemplate,
            Tier0IndonesianParser tier0Parser,
            AccountRepository accountRepository,
            ObjectMapper objectMapper
    ) {
        this.jdbcTemplate = jdbcTemplate;
        this.tier0Parser = tier0Parser;
        this.accountRepository = accountRepository;
        this.objectMapper = objectMapper;
    }

    /**
     * The recipient suggestion the user is answering right now: only when the session's most recent
     * intent was a {@link #SUGGESTION_OUTCOME} logged within the last 5 minutes.
     */
    public Optional<PendingSuggestion> findPendingSuggestion(String userId, String sessionId) {
        if (userId == null || sessionId == null || sessionId.isBlank()) {
            return Optional.empty();
        }
        List<PendingSuggestion> rows = jdbcTemplate.query(
                """
                SELECT id, outcome_code, extracted_alias, extracted_amount, candidates_json,
                       CASE WHEN created_at > SYSTIMESTAMP - INTERVAL '5' MINUTE THEN 1 ELSE 0 END AS fresh
                FROM ASSISTANT_INTENT_LOGS
                WHERE user_id = ? AND session_id = ?
                ORDER BY created_at DESC
                FETCH FIRST 1 ROWS ONLY
                """,
                (rs, rowNum) -> {
                    if (!SUGGESTION_OUTCOME.equals(rs.getString("outcome_code")) || rs.getInt("fresh") != 1) {
                        return null;
                    }
                    List<SuggestedRecipient> candidates = parseCandidates(rs.getString("candidates_json"));
                    if (candidates.isEmpty()) {
                        return null;
                    }
                    long amount = rs.getLong("extracted_amount");
                    return new PendingSuggestion(
                            rs.getString("id"),
                            rs.getString("extracted_alias"),
                            rs.wasNull() ? null : amount,
                            candidates
                    );
                },
                userId, sessionId
        );
        return rows.isEmpty() || rows.getFirst() == null ? Optional.empty() : Optional.of(rows.getFirst());
    }

    private List<SuggestedRecipient> parseCandidates(String json) {
        if (json == null || json.isBlank()) {
            return List.of();
        }
        try {
            List<SuggestedRecipient> out = new ArrayList<>();
            for (JsonNode n : objectMapper.readTree(json)) {
                String id = n.path("id").asString("");
                if (!id.isBlank()) {
                    out.add(new SuggestedRecipient(id, n.path("aliasName").asString(null), n.path("accountHolderName").asString(null)));
                }
            }
            return out;
        } catch (Exception ex) {
            return List.of();
        }
    }

    /** "iya", "betul", "ok lanjut" → YES; "bukan", "salah", "gak" → NO; anything else → NONE. */
    public ConfirmationReply classifyReply(String message) {
        if (message == null) {
            return ConfirmationReply.NONE;
        }
        String lower = message.toLowerCase().trim().replaceAll("^[^\\p{L}]+", "");
        if (REPLY_NO.matcher(lower).find()) {
            return ConfirmationReply.NO;
        }
        if (REPLY_YES.matcher(lower).find()) {
            return ConfirmationReply.YES;
        }
        return ConfirmationReply.NONE;
    }

    /**
     * Picks the suggested recipient the user named ("yang wijaya", "andi pratama"): the candidate sharing
     * the most name tokens with the message, if that best is unique.
     */
    public Optional<SuggestedRecipient> pickCandidateByName(String message, List<SuggestedRecipient> candidates) {
        if (message == null || candidates == null || candidates.isEmpty()) {
            return Optional.empty();
        }
        Set<String> msgTokens = new java.util.HashSet<>();
        for (String t : message.toLowerCase().split("[^\\p{L}]+")) {
            if (t.length() >= 2 && !NAME_STOPWORDS.contains(t)) {
                msgTokens.add(t);
            }
        }
        SuggestedRecipient best = null;
        int bestHits = 0;
        boolean tie = false;
        for (SuggestedRecipient c : candidates) {
            Set<String> nameTokens = new java.util.HashSet<>();
            for (String raw : new String[]{c.aliasName(), c.accountHolderName()}) {
                if (raw != null) {
                    nameTokens.addAll(List.of(raw.toLowerCase().split("[^\\p{L}]+")));
                }
            }
            int hits = 0;
            for (String t : msgTokens) {
                if (nameTokens.contains(t)) {
                    hits++;
                }
            }
            if (hits > bestHits) {
                best = c;
                bestHits = hits;
                tie = false;
            } else if (hits == bestHits && hits > 0) {
                tie = true;
            }
        }
        return (best == null || tie) ? Optional.empty() : Optional.of(best);
    }

    /** Latest ACTIVE (not used, cancelled or expired) assistant transfer draft in this session. */
    public Optional<ActiveDraft> findActiveDraft(String userId, String sessionId) {
        if (userId == null || sessionId == null || sessionId.isBlank()) {
            return Optional.empty();
        }
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                """
                SELECT v.id, v.intent_id, v.recipient_id, v.source_account_id, v.amount, v.dest_account_holder_name
                FROM v_transfer_draft_state v
                JOIN ASSISTANT_INTENT_LOGS l ON l.id = v.intent_id
                WHERE v.user_id = ? AND l.user_id = ? AND l.session_id = ?
                  AND v.draft_state = 'ACTIVE' AND v.recipient_id IS NOT NULL
                ORDER BY v.created_at DESC
                FETCH FIRST 1 ROWS ONLY
                """,
                userId, userId, sessionId
        );
        if (rows.isEmpty()) {
            return Optional.empty();
        }
        Map<String, Object> r = rows.getFirst();
        Object amount = r.get("AMOUNT");
        return Optional.of(new ActiveDraft(
                String.valueOf(r.get("ID")),
                String.valueOf(r.get("INTENT_ID")),
                String.valueOf(r.get("RECIPIENT_ID")),
                r.get("SOURCE_ACCOUNT_ID") != null ? String.valueOf(r.get("SOURCE_ACCOUNT_ID")) : null,
                amount instanceof Number n ? n.longValue() : null,
                String.valueOf(r.get("DEST_ACCOUNT_HOLDER_NAME"))
        ));
    }

    /**
     * Cancels every still-active assistant transfer draft of this session except the ones created
     * by {@code keepIntentId}, so only the latest draft can be executed.
     */
    public int cancelOtherSessionDrafts(String userId, String sessionId, String keepIntentId) {
        if (userId == null || sessionId == null || sessionId.isBlank()) {
            return 0;
        }
        return jdbcTemplate.update(
                """
                UPDATE TRANSFER_DRAFTS d
                SET d.cancelled_at = SYSTIMESTAMP
                WHERE d.user_id = ?
                  AND d.cancelled_at IS NULL
                  AND d.expires_at > SYSTIMESTAMP
                  AND (d.intent_id IS NULL OR d.intent_id <> ?)
                  AND d.intent_id IN (SELECT l.id FROM ASSISTANT_INTENT_LOGS l WHERE l.user_id = ? AND l.session_id = ?)
                  AND NOT EXISTS (SELECT 1 FROM TRANSFERS t WHERE t.draft_id = d.id)
                """,
                userId, keepIntentId, userId, sessionId
        );
    }

    /** Cancels every still-active assistant draft of this session ("gak jadi", "batalin"). */
    public int cancelSessionDrafts(String userId, String sessionId) {
        // No intent id has this value, so no draft is kept.
        return cancelOtherSessionDrafts(userId, sessionId, "-");
    }

    /**
     * Reads a revision relative to {@code current}: "tambah 50rb lagi" adds, "kurangi 20rb" subtracts,
     * "dua kali lipat" doubles and "setengahnya" halves. Empty when the message is not relative or the
     * draft has no amount yet.
     */
    public Optional<RelativeAmount> relativeAmount(String message, Long current) {
        if (message == null || current == null || current <= 0) {
            return Optional.empty();
        }
        String lower = message.toLowerCase();
        Matcher add = REL_ADD.matcher(lower);
        if (add.find()) {
            Long delta = tier0Parser.parseIndonesianAmount(lower.substring(add.start()));
            if (delta != null) {
                long next = current + delta;
                return Optional.of(new RelativeAmount(next, IdrFormatter.formatIdr(current) + " + "
                        + IdrFormatter.formatIdr(delta) + " = " + IdrFormatter.formatIdr(next)));
            }
        }
        Matcher sub = REL_SUB.matcher(lower);
        if (sub.find()) {
            Long delta = tier0Parser.parseIndonesianAmount(lower.substring(sub.start()));
            if (delta != null) {
                long next = current - delta;
                return Optional.of(new RelativeAmount(next > 0 ? next : null, IdrFormatter.formatIdr(current) + " - "
                        + IdrFormatter.formatIdr(delta) + (next > 0 ? " = " + IdrFormatter.formatIdr(next) : "")));
            }
        }
        if (REL_DOUBLE.matcher(lower).find() && tier0Parser.parseIndonesianAmount(lower) == null) {
            long next = current * 2;
            return Optional.of(new RelativeAmount(next, "2 x " + IdrFormatter.formatIdr(current) + " = " + IdrFormatter.formatIdr(next)));
        }
        if (REL_HALF.matcher(lower).find() && tier0Parser.parseIndonesianAmount(lower) == null) {
            long next = current / 2;
            return Optional.of(new RelativeAmount(next > 0 ? next : null,
                    IdrFormatter.formatIdr(current) + " / 2 = " + IdrFormatter.formatIdr(next)));
        }
        return Optional.empty();
    }

    public FollowUpSlots extractSlots(String userId, String message) {
        List<Account> accounts = accountRepository.findByUserIdOrderByIsPrimaryDescAccountNumberAsc(userId).stream()
                .filter(a -> "ACTIVE".equals(a.getStatus()))
                .toList();
        return extractSlots(message, accounts);
    }

    /** Pure variant (no DB) used by {@link #extractSlots(String, String)} and unit tests. */
    public FollowUpSlots extractSlots(String message, List<Account> accounts) {
        if (message == null || message.isBlank()) {
            return new FollowUpSlots(null, null, null);
        }
        String remaining = message;
        Account source = null;
        Matcher sm = SOURCE_PHRASE.matcher(message);
        if (sm.find()) {
            Optional<Account> resolved = resolveSourceAccount(sm.group(1), accounts);
            if (resolved.isPresent()) {
                source = resolved.get();
                // Strip the source phrase so "ganti ke rekening bisnis" is not read as recipient "rekening bisnis".
                remaining = (message.substring(0, sm.start()) + " " + message.substring(sm.end())).trim();
            }
        }
        // Parsed after stripping the source phrase so account digits ("pakai rekening 0002") are not an amount.
        Long amount = tier0Parser.parseIndonesianAmount(remaining);
        String recipient = tier0Parser.extractRecipientQuery(remaining);
        return new FollowUpSlots(amount, recipient, source);
    }

    /**
     * True when the message is nothing but an amount plus revision filler ("300k aja", "jadinya 500k deh").
     * Such messages are unambiguous follow-ups; anything with extra content ("kenapa saldo 500k ku hilang")
     * should be checked against the NLU model before being treated as a revision.
     */
    public boolean isBareAmountRevision(String message) {
        if (message == null || message.isBlank()) {
            return false;
        }
        boolean sawAmount = false;
        for (String tok : message.toLowerCase().split("[\\s,!?]+")) {
            if (tok.isEmpty()) {
                continue;
            }
            if (AMOUNT_TOKEN.matcher(tok).matches()) {
                sawAmount = true;
                continue;
            }
            if (!REVISION_WORDS.contains(tok)) {
                return false;
            }
        }
        return sawAmount || tier0Parser.parseIndonesianAmount(message) != null;
    }

    /**
     * Matches "bisnis", "taplus bni", or the last digits "0002" to one of the user's accounts.
     * Empty when nothing matches or the phrase fits several accounts equally well.
     */
    static Optional<Account> resolveSourceAccount(String phrase, List<Account> accounts) {
        if (phrase == null || accounts == null || accounts.isEmpty()) {
            return Optional.empty();
        }
        String lower = phrase.toLowerCase().trim();
        Matcher dm = DIGITS.matcher(lower);
        if (dm.find()) {
            String digits = dm.group();
            String tail = digits.length() > 4 ? digits.substring(digits.length() - 4) : digits;
            List<Account> hits = accounts.stream()
                    .filter(a -> a.getAccountNumber() != null && a.getAccountNumber().endsWith(tail))
                    .toList();
            return hits.size() == 1 ? Optional.of(hits.getFirst()) : Optional.empty();
        }

        List<String> phraseTokens = new ArrayList<>();
        for (String t : lower.split("[^\\p{L}]+")) {
            if (t.length() >= 2 && !SOURCE_STOPWORDS.contains(t)) {
                phraseTokens.add(t);
            }
        }
        if (phraseTokens.isEmpty()) {
            return Optional.empty();
        }

        Account best = null;
        double bestScore = 0.0;
        boolean tie = false;
        for (Account a : accounts) {
            if (a.getProductName() == null) {
                continue;
            }
            List<String> productTokens = List.of(a.getProductName().toLowerCase().trim().split("\\s+"));
            int matched = 0;
            for (String pt : phraseTokens) {
                for (String nt : productTokens) {
                    boolean fuzzyOk = pt.length() >= 4 && nt.length() >= 4 && FuzzyMatchUtil.osaDistance(pt, nt) <= 1;
                    if (pt.equals(nt) || fuzzyOk) {
                        matched++;
                        break;
                    }
                }
            }
            if (matched == 0) {
                continue;
            }
            // Jaccard over tokens: "taplus" prefers the plain "TAPLUS" account over "TAPLUS BISNIS".
            double score = (double) matched / (phraseTokens.size() + productTokens.size() - matched);
            if (score > bestScore + 1e-9) {
                best = a;
                bestScore = score;
                tie = false;
            } else if (Math.abs(score - bestScore) <= 1e-9) {
                tie = true;
            }
        }
        return (best == null || tie) ? Optional.empty() : Optional.of(best);
    }
}
