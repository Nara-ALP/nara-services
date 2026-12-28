package id.bni.nara.module.assistant.ai;

import id.bni.nara.module.assistant.model.constants.AiProviderTypeEnum;

import java.util.Optional;

public interface LlmNluProvider {

    String providerId();

    AiProviderTypeEnum providerType();

    default boolean isCloudFallbackCandidate() {
        return false;
    }

    default int fallbackPriority() {
        return 100;
    }

    boolean isEnabled();

    Optional<ExtractedNluIntent> extractIntent(String sanitizedMessage);
}
