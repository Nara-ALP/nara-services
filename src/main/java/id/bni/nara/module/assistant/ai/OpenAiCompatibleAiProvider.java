package id.bni.nara.module.assistant.ai;

import id.bni.nara.common.config.AiProviderProperties;
import id.bni.nara.common.config.PiiRedactionLoggingFilter;
import id.bni.nara.module.assistant.model.constants.AiProviderDefaultEnum;
import id.bni.nara.module.assistant.model.constants.AiProviderTypeEnum;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Dedicated OpenAI-compatible NLU provider (Sumopod / OpenAI / Groq / OpenRouter / Ollama).
 * Voice STT has been segregated into {@link OpenAiCompatibleSttProvider} (ISP/LSP).
 */
@Slf4j
@Order(10)
@Component
@RequiredArgsConstructor
public class OpenAiCompatibleAiProvider implements LlmNluProvider {

    private static final String SYSTEM_PROMPT = """
            You are NARA intent extractor for an Indonesian banking assistant (READ-ONLY).
            Never compute financial totals or invent account numbers.
            Return ONLY valid JSON with keys:
            action (TRANSFER|TOPUP_EWALLET|MUTATION_QUERY|SPENDING_ANOMALY|QUEST_PROGRESS|GENERAL_HELP),
            recipientAlias (string or null),
            amount (integer IDR or null),
            ewalletProvider (GOPAY|OVO|LINKAJA or null),
            ewalletHint (string or null),
            categoryCode (FOOD_BEVERAGE|TRANSPORT|SHOPPING|TOPUP|OUTGOING_TRANSFER|HEALTH|SALARY or null),
            period (YYYY-MM or null),
            keywordFilter (string or null),
            confidence (number 0.0-1.0).
            """;

    private final RestClient.Builder restClientBuilder;
    private final ObjectMapper objectMapper;
    private final AiProviderProperties props;

    @Override
    public String providerId() {
        return AiProviderTypeEnum.OPENAI_COMPATIBLE.getConfigValue();
    }

    @Override
    public AiProviderTypeEnum providerType() {
        return AiProviderTypeEnum.OPENAI_COMPATIBLE;
    }

    @Override
    public boolean isCloudFallbackCandidate() {
        return true;
    }

    @Override
    public int fallbackPriority() {
        return 10;
    }

    @Override
    public boolean isEnabled() {
        AiProviderTypeEnum configured = AiProviderTypeEnum.fromConfigValue(props.provider());
        boolean configuredAsPrimaryOrFallback = configured == AiProviderTypeEnum.OPENAI_COMPATIBLE
                || (configured == AiProviderTypeEnum.ONNX_LOCAL && props.cloudFallbackEnabled());
        return configuredAsPrimaryOrFallback
                && props.apiKey() != null && !props.apiKey().isBlank()
                && props.baseUrl() != null && !props.baseUrl().isBlank();
    }

    @Override
    public Optional<ExtractedNluIntent> extractIntent(String message) {
        String sanitizedMessage = PiiRedactionLoggingFilter.redact(message);
        if (!isEnabled() || sanitizedMessage == null || sanitizedMessage.isBlank()) {
            return Optional.empty();
        }
        try {
            String baseUrl = trimTrailingSlash(props.baseUrl());
            RestClient client = restClientBuilder.clone().baseUrl(baseUrl).build();
            String model = (props.chatModel() != null && !props.chatModel().isBlank())
                    ? props.chatModel()
                    : AiProviderDefaultEnum.OPENAI_CHAT_MODEL.getValue();

            Map<String, Object> body = Map.of(
                    "model", model,
                    "temperature", 0.0,
                    "max_tokens", 120,
                    "response_format", Map.of("type", "json_object"),
                    "messages", List.of(
                            Map.of("role", "system", "content", SYSTEM_PROMPT),
                            Map.of("role", "user", "content", sanitizedMessage)
                    )
            );

            String rawResponse = client.post()
                    .uri("/chat/completions")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + props.apiKey().trim())
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(body)
                    .retrieve()
                    .body(String.class);

            if (rawResponse == null || rawResponse.isBlank()) {
                return Optional.empty();
            }

            JsonNode root = objectMapper.readTree(rawResponse);
            String content = root.path("choices").path(0).path("message").path("content").asString("");
            if (content.isBlank()) {
                return Optional.empty();
            }
            String cleanJson = stripMarkdownCodeFences(content);
            ExtractedNluIntent parsed = objectMapper.readValue(cleanJson, ExtractedNluIntent.class);
            return Optional.ofNullable(parsed);
        } catch (Exception ex) {
            log.warn("OpenAI-compatible NLU call failed, falling back gracefully: {}", ex.getMessage());
            return Optional.empty();
        }
    }

    private static String trimTrailingSlash(String url) {
        return url.endsWith("/") ? url.substring(0, url.length() - 1) : url;
    }

    private static String stripMarkdownCodeFences(String text) {
        String s = text.trim();
        if (s.startsWith("```")) {
            int firstNewline = s.indexOf('\n');
            if (firstNewline > 0) {
                s = s.substring(firstNewline + 1);
            }
            if (s.endsWith("```")) {
                s = s.substring(0, s.length() - 3);
            }
        }
        return s.trim();
    }
}
