package id.bni.nara.module.assistant.ai;

import id.bni.nara.common.config.AiProviderProperties;
import id.bni.nara.module.assistant.model.constants.AiProviderTypeEnum;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.Comparator;
import java.util.List;
import java.util.Optional;

/**
 * Strategy router for NLU and Voice STT providers.
 * Depends solely on {@link LlmNluProvider}, {@link VoiceSttProvider}, and {@link LocalNluAnalyzer}
 * abstractions (OCP/DIP) with {@link AiProviderTypeEnum} config keys (no concrete providers or raw string switches).
 */
@Service
public class AiProviderRouter {

    private final AiProviderProperties props;
    private final List<LlmNluProvider> nluProviders;
    private final List<VoiceSttProvider> sttProviders;
    private final Optional<LocalNluAnalyzer> localAnalyzer;
    private final LlmNluProvider disabledNlu;
    private final VoiceSttProvider disabledStt;

    @Autowired
    public AiProviderRouter(
            AiProviderProperties props,
            List<LlmNluProvider> nluProviders,
            List<VoiceSttProvider> sttProviders,
            Optional<LocalNluAnalyzer> localAnalyzer
    ) {
        this.props = props;
        this.nluProviders = nluProviders == null ? List.of() : nluProviders.stream()
                .sorted(Comparator.comparingInt(LlmNluProvider::fallbackPriority))
                .toList();
        this.sttProviders = sttProviders == null ? List.of() : sttProviders.stream()
                .sorted(Comparator.comparingInt(VoiceSttProvider::fallbackPriority))
                .toList();
        this.localAnalyzer = localAnalyzer == null ? Optional.empty() : localAnalyzer;
        DisabledAiProvider fallbackDisabled = new DisabledAiProvider();
        this.disabledNlu = this.nluProviders.stream()
                .filter(p -> p.providerType() == AiProviderTypeEnum.DISABLED)
                .findFirst()
                .orElse(fallbackDisabled);
        this.disabledStt = this.sttProviders.stream()
                .filter(p -> p.providerType() == AiProviderTypeEnum.DISABLED)
                .findFirst()
                .orElse(fallbackDisabled);
    }

    public LlmNluProvider activeLlmProvider() {
        AiProviderTypeEnum configured = AiProviderTypeEnum.fromConfigValue(props.provider());
        Optional<LlmNluProvider> exact = findEnabledNlu(configured);
        if (exact.isPresent()) {
            return exact.get();
        }
        if (configured == AiProviderTypeEnum.ONNX_LOCAL && props.cloudFallbackEnabled()) {
            return nluProviders.stream()
                    .filter(p -> p.isCloudFallbackCandidate() && p.isEnabled())
                    .findFirst()
                    .orElse(disabledNlu);
        }
        return disabledNlu;
    }

    /**
     * Local-model analysis for messages Tier-0 already matched. Present only when the provider is
     * {@link AiProviderTypeEnum#ONNX_LOCAL}, the local analyzer is loaded, and routing mode is not OFF.
     * Cloud providers are never called here, avoiding billable requests on every message.
     */
    public Optional<OnnxLocalNluProvider.Analysis> onnxAnalysisForRouting(String message) {
        if (localAnalyzer.isEmpty()) {
            return Optional.empty();
        }
        LocalNluAnalyzer analyzer = localAnalyzer.get();
        AiProviderTypeEnum configured = AiProviderTypeEnum.fromConfigValue(props.provider());
        if (!analyzer.isEnabled()
                || configured != analyzer.providerType()
                || analyzer.routingMode() == NluRoutingMode.OFF) {
            return Optional.empty();
        }
        return Optional.of(analyzer.analyze(message));
    }

    public NluRoutingMode onnxRoutingMode() {
        return localAnalyzer.map(LocalNluAnalyzer::routingMode).orElse(NluRoutingMode.OFF);
    }

    public VoiceSttProvider activeSttProvider() {
        AiProviderTypeEnum configured = resolveConfiguredSttType();
        Optional<VoiceSttProvider> exact = findEnabledStt(configured);
        if (exact.isPresent()) {
            return exact.get();
        }
        if (configured == AiProviderTypeEnum.ONNX_LOCAL) {
            return sttProviders.stream()
                    .filter(p -> p.providerType() != AiProviderTypeEnum.DISABLED && p.isEnabled())
                    .findFirst()
                    .orElse(disabledStt);
        }
        return disabledStt;
    }

    public Optional<ExtractedNluIntent> extractFallbackIntent(String message) {
        return activeLlmProvider().extractIntent(message);
    }

    public String transcribeAudio(byte[] audioBytes, String filename, String contentType) {
        return activeSttProvider().transcribe(audioBytes, filename, contentType);
    }

    private Optional<LlmNluProvider> findEnabledNlu(AiProviderTypeEnum target) {
        if (target == AiProviderTypeEnum.DISABLED) {
            return Optional.empty();
        }
        return nluProviders.stream()
                .filter(p -> p.providerType() == target && p.isEnabled())
                .findFirst();
    }

    private Optional<VoiceSttProvider> findEnabledStt(AiProviderTypeEnum target) {
        if (target == AiProviderTypeEnum.DISABLED) {
            return Optional.empty();
        }
        return sttProviders.stream()
                .filter(p -> p.providerType() == target && p.isEnabled())
                .findFirst();
    }

    private AiProviderTypeEnum resolveConfiguredSttType() {
        String raw = (props.stt() != null && props.stt().provider() != null && !props.stt().provider().isBlank())
                ? props.stt().provider()
                : props.provider();
        return AiProviderTypeEnum.fromConfigValue(raw);
    }
}
