package id.bni.nara.modules.assistant.ai;

import java.util.Optional;

public interface LlmNluProvider {
    String providerId();
    boolean isEnabled();
    Optional<ExtractedNluIntent> extractIntent(String sanitizedMessage);
}
