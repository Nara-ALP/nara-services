package id.bni.nara.module.assistant.model.constants;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/**
 * Default model names, endpoints, and audio metadata fallbacks for AI/STT providers.
 */
@Getter
@RequiredArgsConstructor
public enum AiProviderDefaultEnum {

    ONNX_PROVIDER_ID("onnx-bert-v1"),
    OPENAI_CHAT_MODEL("gpt-4o-mini"),
    OPENAI_STT_MODEL("whisper-1"),
    OPENAI_STT_LANGUAGE("id"),
    OPENAI_STT_FILENAME("voice-command.m4a"),
    OPENAI_STT_CONTENT_TYPE("audio/m4a"),
    GEMINI_MODEL("gemini-2.5-flash"),
    GEMINI_BASE_URL("https://generativelanguage.googleapis.com/v1beta"),
    GEMINI_AUDIO_MIME_TYPE("audio/mp4"),
    GEMINI_LEGACY_BASE_MARKER("sumopod"),
    GEMINI_STT_INSTRUCTION("Transkripsikan audio berbahasa Indonesia ini apa adanya tanpa komentar tambahan.");

    private final String value;
}
