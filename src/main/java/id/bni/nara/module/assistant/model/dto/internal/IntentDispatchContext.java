package id.bni.nara.module.assistant.model.dto.internal;

import id.bni.nara.module.assistant.model.dto.response.AssistantPayload;

import java.util.function.BiConsumer;

/**
 * Internal dispatch context passed to {@code AssistantIntentHandler} strategies.
 */
public record IntentDispatchContext(
        ResolvedChatIntent resolved,
        String intentId,
        BiConsumer<String, AssistantPayload> persistIntentNow
) {
}
