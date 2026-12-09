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
        /**
         * Gate defaults chosen by train_and_export_onnx.py --calibrate on the validation split (see
         * models/nara-intent-onnx/eval_report.json "calibration"). Re-check them after every retrain.
         */
        public static final double DEFAULT_CONFIDENCE_THRESHOLD = 0.60;
        public static final double DEFAULT_MARGIN_THRESHOLD = 0.20;

        /** Canonical constructor for Spring binding (the record has more than one constructor). */
        @ConstructorBinding
        public OnnxProperties {
        }

        /** Keeps the original four-argument form working for tests and callers. */
        public OnnxProperties(String modelDir, double confidenceThreshold, double marginThreshold, int maxLength) {
            this(modelDir, confidenceThreshold, marginThreshold, maxLength, "shadow");
        }

        public static OnnxProperties defaults() {
            return new OnnxProperties("./models/nara-intent-onnx", DEFAULT_CONFIDENCE_THRESHOLD, DEFAULT_MARGIN_THRESHOLD, 64, "shadow");
        }
    }
}
