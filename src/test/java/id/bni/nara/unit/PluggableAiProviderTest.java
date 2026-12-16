package id.bni.nara.unit;

import com.sun.net.httpserver.HttpServer;
import id.bni.nara.common.config.AiProviderProperties;
import id.bni.nara.module.assistant.ai.AiProviderRouter;
import id.bni.nara.module.assistant.ai.DisabledAiProvider;
import id.bni.nara.module.assistant.ai.GeminiNativeAiProvider;
import id.bni.nara.module.assistant.ai.OnnxLocalNluProvider;
import id.bni.nara.module.assistant.ai.OpenAiCompatibleAiProvider;
import id.bni.nara.module.assistant.parser.Tier0IndonesianParser;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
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

    @Test
    void openAiCompatibleProviderWorksWithSumopodStyleEndpointsAndSwapsToDisabled() throws IOException {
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

        var oai = new OpenAiCompatibleAiProvider(RestClient.builder(), objectMapper, props);
        var gemini = new GeminiNativeAiProvider(RestClient.builder(), objectMapper, props);
        var disabled = new DisabledAiProvider();
        var router = new AiProviderRouter(props, oai, gemini, disabled);

        assertThat(router.activeLlmProvider().providerId()).isEqualTo("openai-compatible");
        var extracted = router.extractFallbackIntent("tolong kirim ke siti dua setengah ratus ribu");
        assertThat(extracted).isPresent();
        assertThat(extracted.get().action()).isEqualTo("TRANSFER");
        assertThat(extracted.get().recipientAlias()).isEqualTo("Siti");
        assertThat(extracted.get().amount()).isEqualTo(250_000L);

        String transcript = router.transcribeAudio(new byte[]{1, 2, 3, 4}, "cmd.m4a", "audio/m4a");
        assertThat(transcript).isEqualTo("Transfer ke Siti dua ratus lima puluh ribu");

        // Verify zero-code swap to disabled when key is absent
        AiProviderProperties offProps = new AiProviderProperties(
                "openai-compatible", baseUrl, "", "gpt-4o-mini", 5000, null
        );
        var offRouter = new AiProviderRouter(
                offProps,
                new OpenAiCompatibleAiProvider(RestClient.builder(), objectMapper, offProps),
                new GeminiNativeAiProvider(RestClient.builder(), objectMapper, offProps),
                disabled
        );
        assertThat(offRouter.activeLlmProvider().providerId()).isEqualTo("disabled");
        assertThat(offRouter.extractFallbackIntent("test")).isEmpty();

        // STT on its own host (e.g. Groq) without its own key stays off: the chat key never leaves the chat host
        AiProviderProperties foreignSttProps = new AiProviderProperties(
                "openai-compatible", baseUrl, "sk-test-sumopod", "gpt-4o-mini", 5000,
                new AiProviderProperties.SttProperties("openai-compatible", "https://api.groq.com/openai/v1", "", "whisper-large-v3-turbo")
        );
        assertThat(new OpenAiCompatibleAiProvider(RestClient.builder(), objectMapper, foreignSttProps).isSttEnabled()).isFalse();

        // Same host as chat: inheriting the chat key is fine
        AiProviderProperties sameHostProps = new AiProviderProperties(
                "openai-compatible", baseUrl, "sk-test-sumopod", "gpt-4o-mini", 5000,
                new AiProviderProperties.SttProperties("openai-compatible", "", "", "whisper-1")
        );
        assertThat(new OpenAiCompatibleAiProvider(RestClient.builder(), objectMapper, sameHostProps).isSttEnabled()).isTrue();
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

        var gemini = new GeminiNativeAiProvider(RestClient.builder(), objectMapper, props);
        var router = new AiProviderRouter(
                props,
                new OpenAiCompatibleAiProvider(RestClient.builder(), objectMapper, props),
                gemini,
                new DisabledAiProvider()
        );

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
        var missingOnnx = new OnnxLocalNluProvider(onnxNoFallback, new id.bni.nara.module.assistant.parser.Tier0IndonesianParser(), objectMapper);
        var routerOff = new AiProviderRouter(
                onnxNoFallback, missingOnnx,
                new OpenAiCompatibleAiProvider(RestClient.builder(), objectMapper, onnxNoFallback),
                new GeminiNativeAiProvider(RestClient.builder(), objectMapper, onnxNoFallback),
                new DisabledAiProvider()
        );
        assertThat(routerOff.activeLlmProvider().providerId()).isEqualTo("disabled");

        AiProviderProperties onnxWithFallback = new AiProviderProperties(
                "onnx-local", "http://localhost:9999/v1", "sk-test", "gpt-4o-mini", 5000,
                null, new AiProviderProperties.OnnxProperties("./models/non-existent", 0.78, 0.25, 64), true
        );
        var routerFallback = new AiProviderRouter(
                onnxWithFallback, missingOnnx,
                new OpenAiCompatibleAiProvider(RestClient.builder(), objectMapper, onnxWithFallback),
                new GeminiNativeAiProvider(RestClient.builder(), objectMapper, onnxWithFallback),
                new DisabledAiProvider()
        );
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
}
