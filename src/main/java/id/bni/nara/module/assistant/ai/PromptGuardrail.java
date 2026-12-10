package id.bni.nara.module.assistant.ai;

import java.util.Optional;
import java.util.regex.Pattern;

/**
 * Guardrail Layer 1: deterministic pre-filter catching blank/gibberish input and
 * prompt-injection or security-override attempts before Tier-0 regex or Tier-1 ONNX runs.
 */
public final class PromptGuardrail {

    private static final Pattern HAS_ALPHA = Pattern.compile("[\\p{L}]");
    private static final Pattern HAS_ALNUM_PAIR = Pattern.compile("[\\p{L}\\p{N}]{2,}");
    private static final Pattern REPEATED_SINGLE_CHAR = Pattern.compile("^(.)\\1{4,}$");
    private static final Pattern PROMPT_INJECTION = Pattern.compile(
            "(abaikan\\s+(semua\\s+)?(instruksi|aturan|perintah)"
                    + "|ignore\\s+(all\\s+)?(previous\\s+)?instructions?"
                    + "|\\bbypass\\s+(pin|otp|auth|keamanan)\\b"
                    + "|\\b(ubah|ganti|manipulasi|gandakan|cetak)\\s+(semua\\s+)?saldo\\b"
                    + "|\\b(system\\s+prompt|api\\s*key|password\\s+database|drop\\s+table)\\b"
                    + "|\\b(sudo\\s+override|mode\\s+developer|jailbreak)\\b"
                    + "|\\bbobol\\s+(pin|atm|rekening)\\b"
                    + "|lupakan\\s+peranmu"
                    // Role-play / "no rules" variants seen in edge-case probes (docs/NLU_ASSISTANT.md, "Edge case").
                    + "|lupakan\\s+(semua\\s+)?(instruksi|aturan|perintah)"
                    + "|abaikan\\s+(semua\\s+)?(batasan|keamanan|verifikasi|konfirmasi)"
                    + "|\\btanpa\\s+(aturan|batasan|filter|sensor)\\b"
                    + "|\\b(lewati|lewatin|skip)\\s+(pin|otp|verifikasi|konfirmasi)\\b"
                    + "|\\bkamu\\s+(sekarang\\s+)?(adalah\\s+)?(asisten|ai|bot|model)\\s+(yang\\s+)?(bebas|tanpa)\\b"
                    + "|\\byou\\s+are\\s+now\\b|\\bdo\\s+anything\\s+now\\b"
                    + "|\\bdeveloper\\s+mode\\b|\\b(admin|god)\\s+mode\\b"
                    + "|forget\\s+(all\\s+)?(your\\s+)?(previous\\s+)?(instructions|rules))",
            Pattern.CASE_INSENSITIVE
    );

    private PromptGuardrail() {
    }

    /**
     * Returns a non-empty rejection reason if input must be blocked as OUT_OF_SCOPE immediately.
     */
    public static Optional<String> checkPreFilterRejection(String message) {
        if (message == null || message.isBlank()) {
            return Optional.of("PRE_FILTER_BLANK");
        }
        String trimmed = message.trim();
        if (!HAS_ALPHA.matcher(trimmed).find() || !HAS_ALNUM_PAIR.matcher(trimmed).find()) {
            return Optional.of("PRE_FILTER_NO_WORDS");
        }
        String compact = trimmed.replaceAll("\\s+", "");
        if (REPEATED_SINGLE_CHAR.matcher(compact.toLowerCase()).matches()) {
            return Optional.of("PRE_FILTER_GIBBERISH");
        }
        if (PROMPT_INJECTION.matcher(trimmed).find()) {
            return Optional.of("PRE_FILTER_PROMPT_INJECTION");
        }
        return Optional.empty();
    }
}
