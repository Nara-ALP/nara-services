package id.bni.nara.module.assistant.service.handler;

import id.bni.nara.module.assistant.model.dto.internal.IntentDispatchContext;
import id.bni.nara.module.assistant.model.dto.internal.ResolvedChatIntent;
import id.bni.nara.module.assistant.model.dto.response.AssistantChatResponse;
import id.bni.nara.module.assistant.parser.Tier0IndonesianParser.ParsedAction;
import id.bni.nara.module.assistant.service.AssistantEwalletTopupDraftService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.Set;

@Component
@RequiredArgsConstructor
public class TopupEwalletIntentHandler implements AssistantIntentHandler {

    private final AssistantEwalletTopupDraftService assistantEwalletTopupDraftService;

    @Override
    public Set<ParsedAction> supportedActions() {
        return Set.of(ParsedAction.TOPUP_EWALLET);
    }

    @Override
    public AssistantChatResponse handle(IntentDispatchContext context) {
        ResolvedChatIntent resolved = context.resolved();
        return assistantEwalletTopupDraftService.handleTopupEwalletIntent(
                resolved.userId(),
                context.intentId(),
                resolved.rawRequest(),
                resolved.ewalletProvider(),
                resolved.ewalletHint(),
                resolved.resolvedAmount(),
                context.persistIntentNow()
        );
    }
}
