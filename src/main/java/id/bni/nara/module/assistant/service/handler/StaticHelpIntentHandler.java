package id.bni.nara.module.assistant.service.handler;

import id.bni.nara.module.assistant.model.constants.AssistantIntentTypeEnum;
import id.bni.nara.module.assistant.model.constants.AssistantReplyMessageEnum;
import id.bni.nara.module.assistant.model.dto.internal.IntentDispatchContext;
import id.bni.nara.module.assistant.model.dto.response.AssistantChatResponse;
import id.bni.nara.module.assistant.parser.Tier0IndonesianParser.ParsedAction;
import org.springframework.stereotype.Component;

import java.util.Set;

@Component
public class StaticHelpIntentHandler implements AssistantIntentHandler {

    @Override
    public Set<ParsedAction> supportedActions() {
        return Set.of(ParsedAction.RECURRING, ParsedAction.NAVIGATE, ParsedAction.UNKNOWN);
    }

    @Override
    public AssistantChatResponse handle(IntentDispatchContext context) {
        AssistantReplyMessageEnum template = context.resolved().resolvedAction() == ParsedAction.RECURRING
                ? AssistantReplyMessageEnum.RECURRING_CONCEPT
                : AssistantReplyMessageEnum.GENERAL_HELP_DEFAULT;
        return new AssistantChatResponse(
                context.intentId(),
                AssistantIntentTypeEnum.GENERAL_HELP.name(),
                template.getTemplate(),
                null
        );
    }
}
