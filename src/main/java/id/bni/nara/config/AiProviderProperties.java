package id.bni.nara.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "nara.ai")
public record AiProviderProperties(
        String provider,
        String baseUrl,
        String apiKey,
        String chatModel,
        int timeoutMs,
        SttProperties stt
) {
    public record SttProperties(
            String provider,
            String baseUrl,
            String apiKey,
            String model
    ) {
    }
}
