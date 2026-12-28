package id.bni.nara.module.assistant.ai;

import id.bni.nara.module.assistant.model.constants.AiProviderTypeEnum;

/**
 * Segregated contract for local low-latency NLU models that also participate in Tier-0 routing analysis
 * (shadow / ask / enforce) without invoking billable cloud LLMs.
 */
public interface LocalNluAnalyzer {

    AiProviderTypeEnum providerType();

    boolean isEnabled();

    NluRoutingMode routingMode();

    OnnxLocalNluProvider.Analysis analyze(String sanitizedMessage);
}
