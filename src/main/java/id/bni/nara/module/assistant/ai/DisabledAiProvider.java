package id.bni.nara.module.assistant.ai;

import id.bni.nara.module.assistant.model.constants.AiProviderTypeEnum;
import id.bni.nara.module.assistant.model.constants.AssistantErrorEnum;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.util.Optional;

@Order(Integer.MAX_VALUE)
@Component
public class DisabledAiProvider implements LlmNluProvider, VoiceSttProvider {

    @Override
    public String providerId() {
        return AiProviderTypeEnum.DISABLED.getConfigValue();
    }

    @Override
    public AiProviderTypeEnum providerType() {
        return AiProviderTypeEnum.DISABLED;
    }

    @Override
    public int fallbackPriority() {
        return Integer.MAX_VALUE;
    }

    @Override
    public boolean isEnabled() {
        return false;
    }

    @Override
    public Optional<ExtractedNluIntent> extractIntent(String sanitizedMessage) {
        return Optional.empty();
    }

    @Override
    public String transcribe(byte[] audioBytes, String filename, String contentType) {
        throw AssistantErrorEnum.STT_PROVIDER_DISABLED.toException();
    }
}
