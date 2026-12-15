package id.bni.nara.module.assistant.ai;

import id.bni.nara.module.assistant.model.constants.AssistantErrorEnum;
import org.springframework.stereotype.Component;

import java.util.Optional;

@Component
public class DisabledAiProvider implements LlmNluProvider, VoiceSttProvider {

    @Override
    public String providerId() {
        return "disabled";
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
