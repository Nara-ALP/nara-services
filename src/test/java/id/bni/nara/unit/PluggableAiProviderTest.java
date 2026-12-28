package id.bni.nara.unit;

import com.sun.net.httpserver.HttpServer;
import id.bni.nara.common.config.AiProviderProperties;
import id.bni.nara.module.assistant.ai.AiProviderRouter;
import id.bni.nara.module.assistant.ai.DisabledAiProvider;
import id.bni.nara.module.assistant.ai.GeminiNativeAiProvider;
import id.bni.nara.module.assistant.ai.GeminiNativeSttProvider;
import id.bni.nara.module.assistant.ai.LlmNluProvider;
import id.bni.nara.module.assistant.ai.LocalNluAnalyzer;
import id.bni.nara.module.assistant.ai.OnnxLocalNluProvider;
import id.bni.nara.module.assistant.ai.OpenAiCompatibleAiProvider;
import id.bni.nara.module.assistant.ai.OpenAiCompatibleSttProvider;
import id.bni.nara.module.assistant.ai.VoiceSttProvider;
import id.bni.nara.module.assistant.parser.Tier0IndonesianParser;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;

class PluggableAiProviderTest {

    private HttpServer server;
    private final ObjectMapper objectMapper = new ObjectMapper();

    @AfterEach
    void tearDown() {
        if (server != null) {
            server.stop(0);
        }
    }

    private AiProviderRouter buildRouter(AiProviderProperties props, OnnxLocalNluProvider onnx) {
        var disabled = new DisabledAiProvider();
        List<LlmNluProvider> nlu = new ArrayList<>();
        if (onnx != null) {
            nlu.add(onnx);
        }
        nlu.add(new OpenAiCompatibleAiProvider(RestClient.builder(), objectMapper, props));
        nlu.add(new GeminiNativeAiProvider(RestClient.builder(), objectMapper, props));
        nlu.add(disabled);

        List<VoiceSttProvider> stt = List.of(
                new OpenAiCompatibleSttProvider(RestClient.builder(), objectMapper, props),
                new GeminiNativeSttProvider(RestClient.builder(), objectMapper, props),
                disabled
        );
        Optional<LocalNluAnalyzer> analyzer = Optional.ofNullable(onnx);
        return new AiProviderRouter(props, nlu, stt, analyzer);
    }

    @Test
    void openAiCompatibleProviderWorksWithSumopodStyleEndpointsAndSwapsToDisabled() throws IOException {
        AtomicReference<String> capturedSttMultipart = new AtomicReference<>();
        server = HttpServer.create(new InetSocketAddress(0), 0);
        server.createContext("/v1/chat/completions", exchange -> {
            String resp = """
                    {
                      "choices": [{
                        "message": {
                          "content": "{\\"action\\":\\"TRANSFER\\",\\"recipientAlias\\":\\"Siti\\",\\"amount\\":250000,\\"confidence\\":0.94}"
                        }
                      }]
                    }
                    """;
            byte[] bytes = resp.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, bytes.length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(bytes);
            }
        });
        server.createContext("/v1/audio/transcriptions", exchange -> {
            capturedSttMultipart.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            String resp = "{\"text\":\"Transfer ke Siti dua ratus lima puluh ribu\"}";
            byte[] bytes = resp.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, bytes.length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(bytes);
            }
        });
        server.start();

        String baseUrl = "http://localhost:" + server.getAddress().getPort() + "/v1";
        AiProviderProperties props = new AiProviderProperties(
                "openai-compatible", baseUrl, "sk-test-sumopod", "gpt-4o-mini", 5000,
                new AiProviderProperties.SttProperties("openai-compatible", baseUrl, "sk-test-sumopod", "whisper-1")
        );

        var router = buildRouter(props, null);

        assertThat(router.activeLlmProvider().providerId()).isEqualTo("openai-compatible");
        var extracted = router.extractFallbackIntent("tolong kirim ke siti dua setengah ratus ribu");
        assertThat(extracted).isPresent();
        assertThat(extracted.get().action()).isEqualTo("TRANSFER");
        assertThat(extracted.get().recipientAlias()).isEqualTo("Siti");
        assertThat(extracted.get().amount()).isEqualTo(250_000L);

        String transcript = router.transcribeAudio(new byte[]{1, 2, 3, 4}, "cmd.m4a", "audio/m4a");
        assertThat(transcript).isEqualTo("Transfer ke Siti dua ratus lima puluh ribu");
        assertThat(capturedSttMultipart.get()).contains("Sahabat Wondr", "BI-FAST", "Taplus");

        // Verify zero-code swap to disabled when key is absent
        AiProviderProperties offProps = new AiProviderProperties(
                "openai-compatible", baseUrl, "", "gpt-4o-mini", 5000, null
        );
        var offRouter = buildRouter(offProps, null);
        assertThat(offRouter.activeLlmProvider().providerId()).isEqualTo("disabled");
        assertThat(offRouter.extractFallbackIntent("test")).isEmpty();

        // STT on its own host (e.g. Groq) without its own key stays off: the chat key never leaves the chat host
        AiProviderProperties foreignSttProps = new AiProviderProperties(
                "openai-compatible", baseUrl, "sk-test-sumopod", "gpt-4o-mini", 5000,
                new AiProviderProperties.SttProperties("openai-compatible", "https://api.groq.com/openai/v1", "", "whisper-large-v3-turbo")
        );
        assertThat(new OpenAiCompatibleSttProvider(RestClient.builder(), objectMapper, foreignSttProps).isEnabled()).isFalse();

        // Same host as chat: inheriting the chat key is fine
        AiProviderProperties sameHostProps = new AiProviderProperties(
                "openai-compatible", baseUrl, "sk-test-sumopod", "gpt-4o-mini", 5000,
                new AiProviderProperties.SttProperties("openai-compatible", "", "", "whisper-1")
        );
        assertThat(new OpenAiCompatibleSttProvider(RestClient.builder(), objectMapper, sameHostProps).isEnabled()).isTrue();
    }

    @Test
    void segregatedSttProviderReportsEnabledHonestlyWhenOnnxLocalHasNoCloudFallback() {
        AiProviderProperties onnxWithGroqStt = new AiProviderProperties(
                "onnx-local", "", "", "gpt-4o-mini", 5000,
                new AiProviderProperties.SttProperties(
                        "openai-compatible", "https://api.groq.com/openai/v1", "gsk-groq-test", "whisper-large-v3-turbo"),
                new AiProviderProperties.OnnxProperties("./models/non-existent", 0.60, 0.20, 64),
                false
        );
        LlmNluProvider cloudNlu = new OpenAiCompatibleAiProvider(RestClient.builder(), objectMapper, onnxWithGroqStt);
        VoiceSttProvider cloudStt = new OpenAiCompatibleSttProvider(RestClient.builder(), objectMapper, onnxWithGroqStt);

        assertThat(cloudNlu.isEnabled()).isFalse();
        assertThat(cloudStt.isEnabled()).isTrue();

        var router = buildRouter(onnxWithGroqStt, null);
        assertThat(router.activeLlmProvider().providerId()).isEqualTo("disabled");
        assertThat(router.activeSttProvider().providerId()).isEqualTo("openai-compatible");
    }

    @Test
    void geminiNativeProviderSwapsCleanlyViaProperties() throws IOException {
        server = HttpServer.create(new InetSocketAddress(0), 0);
        server.createContext("/v1beta/models/gemini-2.5-flash:generateContent", exchange -> {
            String resp = """
                    {
                      "candidates": [{
                        "content": {
                          "parts": [{
                            "text": "{\\"action\\":\\"SPENDING_ANOMALY\\",\\"confidence\\":0.91}"
                          }]
                        }
                      }]
                    }
                    """;
            byte[] bytes = resp.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, bytes.length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(bytes);
            }
        });
        server.start();

        String baseUrl = "http://localhost:" + server.getAddress().getPort() + "/v1beta";
        AiProviderProperties props = new AiProviderProperties(
                "gemini", baseUrl, "gemini-test-key", "gemini-2.5-flash", 5000,
                new AiProviderProperties.SttProperties("gemini", baseUrl, "gemini-test-key", "gemini-2.5-flash")
        );

        var router = buildRouter(props, null);

        assertThat(router.activeLlmProvider().providerId()).isEqualTo("gemini");
        var extracted = router.extractFallbackIntent("kenapa bulan ini boros banget");
        assertThat(extracted).isPresent();
        assertThat(extracted.get().action()).isEqualTo("SPENDING_ANOMALY");
    }

    @Test
    void onnxLocalProviderRoutesAndHonorsCloudFallbackFlag() {
        AiProviderProperties onnxNoFallback = new AiProviderProperties(
                "onnx-local", "http://localhost:9999/v1", "sk-test", "gpt-4o-mini", 5000,
                null, new AiProviderProperties.OnnxProperties("./models/non-existent", 0.78, 0.25, 64), false
        );
        var missingOnnx = new OnnxLocalNluProvider(onnxNoFallback, new Tier0IndonesianParser(), objectMapper);
        var routerOff = buildRouter(onnxNoFallback, missingOnnx);
        assertThat(routerOff.activeLlmProvider().providerId()).isEqualTo("disabled");

        AiProviderProperties onnxWithFallback = new AiProviderProperties(
                "onnx-local", "http://localhost:9999/v1", "sk-test", "gpt-4o-mini", 5000,
                null, new AiProviderProperties.OnnxProperties("./models/non-existent", 0.78, 0.25, 64), true
        );
        var routerFallback = buildRouter(onnxWithFallback, missingOnnx);
        assertThat(routerFallback.activeLlmProvider().providerId()).isEqualTo("openai-compatible");
    }

    @Test
    void cloudProvidersRedactPiiBeforeSendingPrompt() throws IOException {
        AtomicReference<String> capturedOpenAiBody = new AtomicReference<>();
        AtomicReference<String> capturedGeminiBody = new AtomicReference<>();

        server = HttpServer.create(new InetSocketAddress(0), 0);
        server.createContext("/v1/chat/completions", exchange -> {
            capturedOpenAiBody.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            byte[] bytes = "{\"choices\":[{\"message\":{\"content\":\"{\\\"action\\\":\\\"TRANSFER\\\",\\\"confidence\\\":0.9}\"}}]}"
                    .getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, bytes.length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(bytes);
            }
        });
        server.createContext("/v1beta/models/gemini-2.5-flash:generateContent", exchange -> {
            capturedGeminiBody.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            byte[] bytes = "{\"candidates\":[{\"content\":{\"parts\":[{\"text\":\"{\\\"action\\\":\\\"TRANSFER\\\",\\\"confidence\\\":0.9}\"}]}}]}"
                    .getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, bytes.length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(bytes);
            }
        });
        server.start();

        String rawPiiMessage = "kirim 250000 ke rekening 1000000001 pin saya 123456 email budi@bni.co.id hp +62 812-3456-7890";

        String oaiUrl = "http://localhost:" + server.getAddress().getPort() + "/v1";
        AiProviderProperties oaiProps = new AiProviderProperties(
                "openai-compatible", oaiUrl, "sk-test", "gpt-4o-mini", 5000, null
        );
        new OpenAiCompatibleAiProvider(RestClient.builder(), objectMapper, oaiProps).extractIntent(rawPiiMessage);

        String geminiUrl = "http://localhost:" + server.getAddress().getPort() + "/v1beta";
        AiProviderProperties geminiProps = new AiProviderProperties(
                "gemini", geminiUrl, "gem-test", "gemini-2.5-flash", 5000, null
        );
        new GeminiNativeAiProvider(RestClient.builder(), objectMapper, geminiProps).extractIntent(rawPiiMessage);

        assertThat(capturedOpenAiBody.get())
                .doesNotContain("1000000001", "123456", "budi@bni.co.id", "812-3456-7890")
                .contains("******001", "pin saya ******", "******890");
        assertThat(capturedGeminiBody.get())
                .doesNotContain("1000000001", "123456", "budi@bni.co.id", "812-3456-7890")
                .contains("******001", "pin saya ******", "******890");
    }

    @Test
    void sharedRestClientBuilderIsClonedAndNeverMutatedAcrossProviders() throws IOException {
        AtomicReference<String> hitPath = new AtomicReference<>();
        server = HttpServer.create(new InetSocketAddress(0), 0);
        server.createContext("/chat-api/chat/completions", exchange -> {
            byte[] bytes = "{\"choices\":[{\"message\":{\"content\":\"{\\\"action\\\":\\\"TRANSFER\\\",\\\"confidence\\\":0.9}\"}}]}"
                    .getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, bytes.length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(bytes);
            }
        });
        server.createContext("/stt-api/audio/transcriptions", exchange -> {
            byte[] bytes = "{\"text\":\"cek saldo\"}".getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, bytes.length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(bytes);
            }
        });
        server.createContext("/original/ping", exchange -> {
            hitPath.set(exchange.getRequestURI().getPath());
            byte[] bytes = "ok".getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(200, bytes.length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(bytes);
            }
        });
        server.start();

        String host = "http://localhost:" + server.getAddress().getPort();
        RestClient.Builder sharedBuilder = RestClient.builder().baseUrl(host + "/original");
        AiProviderProperties props = new AiProviderProperties(
                "openai-compatible", host + "/chat-api", "sk-chat", "gpt-4o-mini", 5000,
                new AiProviderProperties.SttProperties("openai-compatible", host + "/stt-api", "sk-stt", "whisper-1")
        );

        var chatProvider = new OpenAiCompatibleAiProvider(sharedBuilder, objectMapper, props);
        var sttProvider = new OpenAiCompatibleSttProvider(sharedBuilder, objectMapper, props);

        assertThat(chatProvider.extractIntent("transfer 50rb ke budi")).isPresent();
        assertThat(sttProvider.transcribe(new byte[]{1, 2, 3}, "a.m4a", "audio/m4a")).isEqualTo("cek saldo");

        // Shared builder must still point to /original, proving neither provider mutated it
        String ping = sharedBuilder.build().get().uri("/ping").retrieve().body(String.class);
        assertThat(ping).isEqualTo("ok");
        assertThat(hitPath.get()).isEqualTo("/original/ping");
    }
}
