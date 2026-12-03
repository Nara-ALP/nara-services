package id.bni.nara.common.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "nara.fees")
public record FeeProperties(
        long ewalletTopup
) {
}
