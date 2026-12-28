package id.bni.nara.module.assistant.ai;

import id.bni.nara.common.config.AiProviderProperties;
import id.bni.nara.common.config.PiiRedactionLoggingFilter;
import id.bni.nara.module.assistant.model.constants.AiProviderDefaultEnum;
import id.bni.nara.module.assistant.model.constants.AiProviderTypeEnum;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.annotation.Order;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Dedicated Google Gemini NLU provider (enabled when NARA_AI_PROVIDER=gemini or cloud fallback).
 * Voice STT has been segregated into {@link GeminiNativeSttProvider} (ISP/LSP).
 */
@Slf4j
@Order(20)
@Component
@RequiredArgsConstructor
public class GeminiNativeAiProvider implements LlmNluProvider {

    private static final String SYSTEM_PROMPT = """
            Extract Indonesian banking assistant intent as strict JSON ONLY.
            Keys: action (TRANSFER|TOPUP_EWALLET|MUTATION_QUERY|SPENDING_ANOMALY|QUEST_PROGRESS|GENERAL_HELP),
            recipientAlias, amount (integer IDR), ewalletProvider (GOPAY|OVO|LINKAJA), ewalletHint,
            categoryCode, period (YYYY-MM), keywordFilter, confidence (0.0-1.0).
            """;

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
    public boolean isCloudFallbackCandidate() {
        return true;
    }

    @Override
    public int fallbackPriority() {
        return 20;
    }

    @Override
    public boolean isEnabled() {
        AiProviderTypeEnum configured = AiProviderTypeEnum.fromConfigValue(props.provider());
        boolean configuredAsPrimaryOrFallback = configured == AiProviderTypeEnum.GEMINI
                || (configured == AiProviderTypeEnum.ONNX_LOCAL && props.cloudFallbackEnabled());
        return configuredAsPrimaryOrFallback
                && props.apiKey() != null && !props.apiKey().isBlank();
    }

    @Override
    public Optional<ExtractedNluIntent> extractIntent(String message) {
        String sanitizedMessage = PiiRedactionLoggingFilter.redact(message);
        if (!isEnabled() || sanitizedMessage == null || sanitizedMessage.isBlank()) {
            return Optional.empty();
        }
        try {
            String baseUrl = resolveBaseUrl(props.baseUrl());
            String model = (props.chatModel() != null && !props.chatModel().isBlank())
                    ? props.chatModel()
                    : AiProviderDefaultEnum.GEMINI_MODEL.getValue();

            Map<String, Object> payload = Map.of(
                    "contents", List.of(Map.of(
                            "parts", List.of(Map.of("text", SYSTEM_PROMPT + "\nUser: " + sanitizedMessage))
                    )),
                    "generationConfig", Map.of(
                            "temperature", 0.0,
                            "maxOutputTokens", 150,
                            "responseMimeType", "application/json"
                    )
            );

            RestClient client = restClientBuilder.clone().baseUrl(baseUrl).build();
            String raw = client.post()
                    .uri("/models/{model}:generateContent", model)
                    .header("x-goog-api-key", props.apiKey().trim())
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(payload)
                    .retrieve()
                    .body(String.class);

            if (raw == null || raw.isBlank()) {
                return Optional.empty();
            }
            JsonNode root = objectMapper.readTree(raw);
            String text = root.path("candidates").path(0).path("content").path("parts").path(0).path("text").asString("");
            if (text.isBlank()) {
                return Optional.empty();
            }
            return Optional.ofNullable(objectMapper.readValue(text.trim(), ExtractedNluIntent.class));
        } catch (Exception ex) {
            log.warn("Gemini NLU call failed: {}", ex.getMessage());
            return Optional.empty();
        }
    }

    private static String resolveBaseUrl(String configured) {
        if (configured == null || configured.isBlank()
                || configured.contains(AiProviderDefaultEnum.GEMINI_LEGACY_BASE_MARKER.getValue())) {
            return AiProviderDefaultEnum.GEMINI_BASE_URL.getValue();
        }
        return configured.endsWith("/") ? configured.substring(0, configured.length() - 1) : configured;
    }
}
