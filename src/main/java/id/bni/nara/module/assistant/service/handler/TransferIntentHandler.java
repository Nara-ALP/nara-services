package id.bni.nara.module.assistant.service.handler;

import id.bni.nara.module.assistant.model.dto.internal.IntentDispatchContext;
import id.bni.nara.module.assistant.model.dto.internal.ResolvedChatIntent;
import id.bni.nara.module.assistant.model.dto.response.AssistantChatResponse;
import id.bni.nara.module.assistant.parser.Tier0IndonesianParser.ParsedAction;
import id.bni.nara.module.assistant.service.AssistantTransferService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.Set;

@Component
@RequiredArgsConstructor
public class TransferIntentHandler implements AssistantIntentHandler {

    private final AssistantTransferService assistantTransferService;

    @Override
    public Set<ParsedAction> supportedActions() {
        return Set.of(ParsedAction.TRANSFER);
    }

    @Override
    public AssistantChatResponse handle(IntentDispatchContext context) {
        ResolvedChatIntent resolved = context.resolved();
        if (resolved.followUpDraft() != null) {
            return assistantTransferService.handleTransferFollowUp(
                    resolved.userId(),
                    context.intentId(),
                    resolved.effectiveRequest(),
                    resolved.followUpDraft(),
                    resolved.followUpSlots(),
                    context.persistIntentNow()
            );
        }
        return assistantTransferService.handleTransferIntent(
                resolved.userId(),
                context.intentId(),
                resolved.effectiveRequest(),
                resolved.recipientAlias(),
                resolved.resolvedAmount(),
                context.persistIntentNow()
        );
    }
}
