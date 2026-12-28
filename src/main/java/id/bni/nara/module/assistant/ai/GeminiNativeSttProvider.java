package id.bni.nara.module.assistant.ai;

import id.bni.nara.common.config.AiProviderProperties;
import id.bni.nara.common.exception.error.BusinessException;
import id.bni.nara.module.assistant.model.constants.AiProviderDefaultEnum;
import id.bni.nara.module.assistant.model.constants.AiProviderTypeEnum;
import id.bni.nara.module.assistant.model.constants.AssistantErrorEnum;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.annotation.Order;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.util.Base64;
import java.util.List;
import java.util.Map;

/**
 * Dedicated Google Gemini Voice STT provider.
 * Separated from {@link GeminiNativeAiProvider} so {@link #isEnabled()} strictly reflects STT readiness (ISP/LSP).
 */
@Slf4j
@Order(20)
@Component
@RequiredArgsConstructor
public class GeminiNativeSttProvider implements VoiceSttProvider {

    private final RestClient.Builder restClientBuilder;
    private final ObjectMapper objectMapper;
    private final AiProviderProperties props;

    @Override
    public String providerId() {
        return AiProviderTypeEnum.GEMINI.getConfigValue();
    }

    @Override
    public AiProviderTypeEnum providerType() {
        return AiProviderTypeEnum.GEMINI;
    }

    @Override
    public int fallbackPriority() {
        return 20;
    }

    @Override
    public boolean isEnabled() {
        AiProviderTypeEnum sttType = resolveConfiguredSttType();
        boolean eligible = sttType == AiProviderTypeEnum.GEMINI
                || (sttType == AiProviderTypeEnum.ONNX_LOCAL && props.cloudFallbackEnabled());
        if (!eligible) {
            return false;
        }
        String sttKey = resolveSttApiKey();
        return sttKey != null && !sttKey.isBlank();
    }

    @Override
    public String transcribe(byte[] audioBytes, String filename, String contentType) {
        if (!isEnabled()) {
            throw AssistantErrorEnum.STT_PROVIDER_UNAVAILABLE.toException();
        }
        try {
            String baseUrl = resolveBaseUrl(
                    props.stt() != null && props.stt().baseUrl() != null ? props.stt().baseUrl() : props.baseUrl()
            );
            String key = resolveSttApiKey();
            String model = (props.stt() != null && props.stt().model() != null && !props.stt().model().isBlank())
                    ? props.stt().model()
                    : AiProviderDefaultEnum.GEMINI_MODEL.getValue();
            String mime = (contentType != null && !contentType.isBlank())
                    ? contentType
                    : AiProviderDefaultEnum.GEMINI_AUDIO_MIME_TYPE.getValue();

            Map<String, Object> payload = Map.of(
                    "contents", List.of(Map.of(
                            "parts", List.of(
                                    Map.of("text", AiProviderDefaultEnum.GEMINI_STT_INSTRUCTION.getValue()),
                                    Map.of("inlineData", Map.of(
                                            "mimeType", mime,
                                            "data", Base64.getEncoder().encodeToString(audioBytes)
                                    ))
                            )
                    ))
            );

            RestClient client = restClientBuilder.clone().baseUrl(baseUrl).build();
            String raw = client.post()
                    .uri("/models/{model}:generateContent", model)
                    .header("x-goog-api-key", key.trim())
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(payload)
                    .retrieve()
                    .body(String.class);

            if (raw == null || raw.isBlank()) {
                return "";
            }
            JsonNode root = objectMapper.readTree(raw);
            return root.path("candidates").path(0).path("content").path("parts").path(0).path("text").asString("").trim();
        } catch (BusinessException ex) {
            throw ex;
        } catch (Exception ex) {
            log.warn("Gemini STT call failed: {}", ex.getMessage());
            throw AssistantErrorEnum.STT_TRANSCRIPTION_FAILED.toException();
        }
    }

    private AiProviderTypeEnum resolveConfiguredSttType() {
        String raw = (props.stt() != null && props.stt().provider() != null && !props.stt().provider().isBlank())
                ? props.stt().provider()
                : props.provider();
        return AiProviderTypeEnum.fromConfigValue(raw);
    }

    private String resolveSttApiKey() {
        if (props.stt() != null && props.stt().apiKey() != null && !props.stt().apiKey().isBlank()) {
            return props.stt().apiKey();
        }
        return props.apiKey();
    }

    private static String resolveBaseUrl(String configured) {
        if (configured == null || configured.isBlank()
                || configured.contains(AiProviderDefaultEnum.GEMINI_LEGACY_BASE_MARKER.getValue())) {
            return AiProviderDefaultEnum.GEMINI_BASE_URL.getValue();
        }
        return configured.endsWith("/") ? configured.substring(0, configured.length() - 1) : configured;
    }
}
