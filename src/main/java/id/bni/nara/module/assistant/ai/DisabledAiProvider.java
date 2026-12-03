package id.bni.nara.module.assistant.ai;

import id.bni.nara.common.constants.ErrorCodeEnum;
import id.bni.nara.common.exception.error.BusinessException;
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
        throw new BusinessException(ErrorCodeEnum.FEATURE_MAINTENANCE,
                "Provider STT dalam mode disabled/offline. Silakan ketik perintah di chat.");
    }
}
