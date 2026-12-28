package id.bni.nara.module.assistant.model.constants;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

import java.util.Locale;

/**
 * Canonical configuration keys for pluggable NLU and Voice STT providers (replaces raw provider strings).
 */
@Getter
@RequiredArgsConstructor
public enum AiProviderTypeEnum {

    ONNX_LOCAL("onnx-local"),
    OPENAI_COMPATIBLE("openai-compatible"),
    GEMINI("gemini"),
    DISABLED("disabled");

    private final String configValue;

    public static AiProviderTypeEnum fromConfigValue(String raw) {
        if (raw == null || raw.isBlank()) {
            return DISABLED;
        }
        String normalized = raw.trim().toLowerCase(Locale.ROOT);
        for (AiProviderTypeEnum candidate : values()) {
            if (candidate.configValue.equals(normalized)) {
                return candidate;
            }
        }
        return DISABLED;
    }
}
