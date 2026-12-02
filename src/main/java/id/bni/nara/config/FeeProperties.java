package id.bni.nara.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "nara.fees")
public record FeeProperties(
        long ewalletTopup
) {
}
