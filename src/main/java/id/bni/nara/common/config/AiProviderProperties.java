package id.bni.nara.common.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.ConstructorBinding;

@ConfigurationProperties(prefix = "nara.ai")
public record AiProviderProperties(
        String provider,
        String baseUrl,
        String apiKey,
        String chatModel,
        int timeoutMs,
        SttProperties stt,
        OnnxProperties onnx,
        boolean cloudFallbackEnabled
) {
    /**
     * Canonical constructor used by Spring to bind nara.ai.* properties.
     * Must be marked explicitly because this record has more than one constructor.
     */
    @ConstructorBinding
    public AiProviderProperties {
    }

    /**
     * Convenience constructor preserving compatibility for tests that only configure cloud LLM + STT fields.
     */
    public AiProviderProperties(
            String provider,
            String baseUrl,
            String apiKey,
            String chatModel,
            int timeoutMs,
            SttProperties stt
    ) {
        this(provider, baseUrl, apiKey, chatModel, timeoutMs, stt, OnnxProperties.defaults(), false);
    }

    public record SttProperties(
            String provider,
            String baseUrl,
            String apiKey,
            String model
    ) {
    }

    public record OnnxProperties(
            String modelDir,
            double confidenceThreshold,
            double marginThreshold,
            int maxLength,
            String routingMode
    ) {
        /** Canonical constructor for Spring binding (the record has more than one constructor). */
        @ConstructorBinding
        public OnnxProperties {
        }

        /** Keeps the original four-argument form working for tests and callers. */
        public OnnxProperties(String modelDir, double confidenceThreshold, double marginThreshold, int maxLength) {
            this(modelDir, confidenceThreshold, marginThreshold, maxLength, "shadow");
        }

        public static OnnxProperties defaults() {
            return new OnnxProperties("./models/nara-intent-onnx", 0.78, 0.25, 64, "shadow");
        }
    }
}
