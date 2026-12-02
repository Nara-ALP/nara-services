package id.bni.nara.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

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
            int maxLength
    ) {
        public static OnnxProperties defaults() {
            return new OnnxProperties("./models/nara-intent-onnx", 0.78, 0.25, 64);
        }
    }
}
