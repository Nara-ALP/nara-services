package id.bni.nara.module.assistant.ai;

import id.bni.nara.module.assistant.model.constants.AiProviderTypeEnum;

public interface VoiceSttProvider {

    String providerId();

    AiProviderTypeEnum providerType();

    default int fallbackPriority() {
        return 100;
    }

    boolean isEnabled();

    String transcribe(byte[] audioBytes, String filename, String contentType);
}
