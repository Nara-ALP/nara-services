package id.bni.nara.modules.assistant.ai;

public interface VoiceSttProvider {
    String providerId();
    boolean isEnabled();
    String transcribe(byte[] audioBytes, String filename, String contentType);
}
