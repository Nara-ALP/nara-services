package id.bni.nara.module.assistant.service.handler;

import id.bni.nara.module.assistant.model.dto.internal.IntentDispatchContext;
import id.bni.nara.module.assistant.model.dto.response.AssistantChatResponse;
import id.bni.nara.module.assistant.parser.Tier0IndonesianParser.ParsedAction;

import java.util.Set;

/**
 * Strategy contract for dispatching resolved assistant intents (OCP: add a new intent by adding
 * a new handler bean rather than modifying a central switch in {@code AssistantService}).
 */
public interface AssistantIntentHandler {

    Set<ParsedAction> supportedActions();

    AssistantChatResponse handle(IntentDispatchContext context);
}
