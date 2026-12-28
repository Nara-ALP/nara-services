package id.bni.nara.module.assistant.ai;

import id.bni.nara.common.config.AiProviderProperties;
import id.bni.nara.common.exception.error.BusinessException;
import id.bni.nara.module.assistant.model.constants.AiProviderDefaultEnum;
import id.bni.nara.module.assistant.model.constants.AiProviderTypeEnum;
import id.bni.nara.module.assistant.model.constants.AssistantErrorEnum;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.annotation.Order;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * Dedicated OpenAI-compatible Whisper STT provider (e.g. Groq / OpenAI / Sumopod).
 * Separated from {@link OpenAiCompatibleAiProvider} so {@link #isEnabled()} strictly reflects STT readiness (ISP/LSP).
 */
@Slf4j
@Order(10)
@Component
@RequiredArgsConstructor
public class OpenAiCompatibleSttProvider implements VoiceSttProvider {

    /** Zero-PII domain vocabulary hint for Whisper STT to prevent mishearing BNI/wondr terms. */
    static final String STT_DOMAIN_PROMPT =
            "NARA Sahabat Wondr by BNI. Transfer, BI-FAST, QRIS, Taplus, Taplus Muda, Taplus Bisnis, "
                    + "Deposito, Giro, DPLK Simponi, Kartu Kredit. Isi GoPay, OVO, LinkAja, DANA, ShopeePay, e-wallet. "
                    + "Mutasi, pengeluaran, pemasukan, anomali, boros, Quest, Healthy XP, wondr Wrapped, wondr Poin. "
                    + "Nominal: rupiah, ribu, juta, gopek, cepek, gocap, goban, ceban, goceng, seceng.";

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
    public int fallbackPriority() {
        return 10;
    }

    @Override
    public boolean isEnabled() {
        AiProviderTypeEnum sttType = resolveConfiguredSttType();
        boolean eligible = sttType == AiProviderTypeEnum.OPENAI_COMPATIBLE
                || (sttType == AiProviderTypeEnum.ONNX_LOCAL && props.cloudFallbackEnabled());
        if (!eligible) {
            return false;
        }
        String sttKey = resolveSttApiKey();
        String sttUrl = resolveSttBaseUrl();
        return sttKey != null && !sttKey.isBlank()
                && sttUrl != null && !sttUrl.isBlank();
    }

    @Override
    public String transcribe(byte[] audioBytes, String filename, String contentType) {
        if (!isEnabled()) {
            throw AssistantErrorEnum.STT_PROVIDER_UNAVAILABLE.toException();
        }
        try {
            String sttUrl = trimTrailingSlash(resolveSttBaseUrl());
            String sttKey = resolveSttApiKey();
            String sttModel = (props.stt() != null && props.stt().model() != null && !props.stt().model().isBlank())
                    ? props.stt().model()
                    : AiProviderDefaultEnum.OPENAI_STT_MODEL.getValue();

            String safeName = (filename != null && !filename.isBlank())
                    ? filename
                    : AiProviderDefaultEnum.OPENAI_STT_FILENAME.getValue();
            MediaType fileMediaType = (contentType != null && !contentType.isBlank())
                    ? MediaType.parseMediaType(contentType)
                    : MediaType.parseMediaType(AiProviderDefaultEnum.OPENAI_STT_CONTENT_TYPE.getValue());

            HttpHeaders fileHeaders = new HttpHeaders();
            fileHeaders.setContentType(fileMediaType);
            ByteArrayResource resource = new ByteArrayResource(audioBytes) {
                @Override
                public String getFilename() {
                    return safeName;
                }
            };

            MultiValueMap<String, Object> multipart = new LinkedMultiValueMap<>();
            multipart.add("file", new HttpEntity<>(resource, fileHeaders));
            multipart.add("model", sttModel);
            multipart.add("language", AiProviderDefaultEnum.OPENAI_STT_LANGUAGE.getValue());
            multipart.add("prompt", STT_DOMAIN_PROMPT);

            RestClient client = restClientBuilder.clone().baseUrl(sttUrl).build();
            String rawResponse = client.post()
                    .uri("/audio/transcriptions")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + sttKey.trim())
                    .contentType(MediaType.MULTIPART_FORM_DATA)
                    .body(multipart)
                    .retrieve()
                    .body(String.class);

            if (rawResponse == null || rawResponse.isBlank()) {
                return "";
            }
            JsonNode root = objectMapper.readTree(rawResponse);
            return root.path("text").asString("").trim();
        } catch (BusinessException ex) {
            throw ex;
        } catch (Exception ex) {
            log.warn("OpenAI-compatible STT call failed: {}", ex.getMessage());
            throw AssistantErrorEnum.STT_TRANSCRIPTION_FAILED.toException();
        }
    }

    private AiProviderTypeEnum resolveConfiguredSttType() {
        String raw = (props.stt() != null && props.stt().provider() != null && !props.stt().provider().isBlank())
                ? props.stt().provider()
                : props.provider();
        return AiProviderTypeEnum.fromConfigValue(raw);
    }

    /**
     * The chat key may only go to the chat host. When STT has its own host (e.g. Groq) it requires its
     * own API key so the chat key never leaves the chat vendor.
     */
    private String resolveSttApiKey() {
        if (props.stt() == null) {
            return props.apiKey();
        }
        if (props.stt().apiKey() != null && !props.stt().apiKey().isBlank()) {
            return props.stt().apiKey();
        }
        boolean ownHost = props.stt().baseUrl() != null && !props.stt().baseUrl().isBlank();
        return ownHost ? null : props.apiKey();
    }

    private String resolveSttBaseUrl() {
        if (props.stt() != null && props.stt().baseUrl() != null && !props.stt().baseUrl().isBlank()) {
            return props.stt().baseUrl();
        }
        return props.baseUrl();
    }

    private static String trimTrailingSlash(String url) {
        return url.endsWith("/") ? url.substring(0, url.length() - 1) : url;
    }
}
